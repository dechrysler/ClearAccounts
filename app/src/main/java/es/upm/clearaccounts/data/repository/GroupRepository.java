package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.CategoryDao;
import es.upm.clearaccounts.data.local.dao.ExpenseDao;
import es.upm.clearaccounts.data.local.dao.GroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteCategoryDao;
import es.upm.clearaccounts.data.local.dao.SQLiteExpenseDao;
import es.upm.clearaccounts.data.local.dao.SQLiteGroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteSettlementDao;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.SettlementDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupMember;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.CoOwnerRequest;
import es.upm.clearaccounts.data.remote.dto.GroupRequest;
import es.upm.clearaccounts.data.remote.dto.JoinGroupRequest;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import retrofit2.Response;

/**
 * Acceso a los grupos, sus miembros, saldos y liquidaciones.
 *
 * Lecturas desde SQLite (funcionan sin conexión); los saldos y las deudas se calculan aquí
 * con {@link BalanceCalculator}. Las escrituras van al servidor y, si van bien, se copian a
 * SQLite. Tras crear un grupo o unirse, conviene sincronizar para traer sus miembros.
 */
public final class GroupRepository {

    private static final String TAG = "GroupRepository";
    /** Cuántos pagos recientes se muestran en Inicio (F26). */
    private static final int HOME_LATEST_PAYMENTS = 5;
    private static GroupRepository instance;

    private final Context appContext;
    private final GroupDao groupDao;
    private final ExpenseDao expenseDao;
    private final SettlementDao settlementDao;
    private final UserDao userDao;
    private final CategoryDao categoryDao;
    private final AppExecutors executors = AppExecutors.get();

    public static synchronized GroupRepository getInstance(Context context) {
        if (instance == null) {
            instance = new GroupRepository(context.getApplicationContext());
        }
        return instance;
    }

    private GroupRepository(Context appContext) {
        this.appContext = appContext;
        ClearAccountsDbHelper dbHelper = ClearAccountsDbHelper.getInstance(appContext);
        groupDao = new SQLiteGroupDao(dbHelper);
        expenseDao = new SQLiteExpenseDao(dbHelper);
        settlementDao = new SQLiteSettlementDao(dbHelper);
        userDao = new SQLiteUserDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
    }

    // ------------------------------------------------------------------ lecturas (SQLite)

    /** Filas de la lista de grupos con mi saldo en cada uno. */
    public void getRows(RepositoryCallback<List<GroupRow>> callback) {
        executors.io().execute(() -> {
            long me = SessionManager.getInstance().getUserId();
            List<GroupRow> rows = new ArrayList<>();
            for (Group group : groupDao.getAll()) {
                List<GroupMember> members = groupDao.getMembers(group.getId());
                Long myBalance = balances(group.getId(), members).get(me);
                rows.add(new GroupRow(group.getId(), group.getName(), group.getImageUrl(),
                        members.size(), myBalance == null ? 0L : myBalance));
            }
            executors.main(() -> callback.onSuccess(rows));
        });
    }

    /** Grupos (para el desplegable del formulario de gasto). */
    public void getGroups(RepositoryCallback<List<Group>> callback) {
        executors.io().execute(() -> {
            List<Group> groups = groupDao.getAll();
            executors.main(() -> callback.onSuccess(groups));
        });
    }

    /** Miembros de un grupo con sus nombres, ordenados por id. */
    public void getMembers(long groupId, RepositoryCallback<List<GroupDetail.Member>> callback) {
        executors.io().execute(() -> {
            List<GroupDetail.Member> members = membersOf(groupId);
            executors.main(() -> callback.onSuccess(members));
        });
    }

    /** Detalle completo de un grupo; null en onSuccess si ya no existe. */
    public void getDetail(long groupId, RepositoryCallback<GroupDetail> callback) {
        executors.io().execute(() -> {
            GroupDetail detail = getDetailBlocking(groupId);
            executors.main(() -> callback.onSuccess(detail));
        });
    }

    @Nullable
    private GroupDetail getDetailBlocking(long groupId) {
        Group group = groupDao.getById(groupId);
        if (group == null) {
            return null;
        }
        long me = SessionManager.getInstance().getUserId();
        List<GroupMember> memberRows = groupDao.getMembers(groupId);
        List<GroupDetail.Member> members = membersOf(groupId);
        Map<Long, String> names = new HashMap<>();
        for (GroupDetail.Member member : members) {
            names.put(member.getUserId(), member.getName());
        }

        // Filas de gastos del grupo (misma fila que la lista de Gastos).
        Map<Long, Category> categories = categoriesById();
        List<ExpenseRow> rows = new ArrayList<>();
        long total = 0;
        for (Expense expense : expenseDao.getByGroup(groupId)) {
            total += expense.getAmountCents();
            rows.add(expenseRow(expense, names, categories));
        }

        Map<Long, Long> balances = balances(groupId, memberRows);
        List<GroupDetail.Debt> debts = new ArrayList<>();
        for (BalanceCalculator.Transfer transfer : BalanceCalculator.simplify(balances)) {
            debts.add(new GroupDetail.Debt(transfer,
                    nameOrUnknown(names, transfer.getFromUserId()),
                    nameOrUnknown(names, transfer.getToUserId())));
        }
        Long myBalance = balances.get(me);
        return new GroupDetail(group, members, rows, debts, total,
                myBalance == null ? 0L : myBalance, group.getCreatedBy() == me,
                group.getCoOwnerId() != null && group.getCoOwnerId() == me);
    }

    /**
     * Gastos de un grupo preparados como filas de la lista (F23), filtrados en memoria por
     * texto (concepto, sin distinguir mayúsculas), mes yyyy-MM, categoría (si es > 0) y
     * pagador (si payerId > 0). El tipo del filtro se ignora porque en un grupo todos los
     * gastos son compartidos. Lee de SQLite en segundo plano y entrega las filas en el hilo
     * principal, así que los filtros funcionan también sin conexión.
     */
    public void getExpenseRows(long groupId, ExpenseFilter filter, long payerId,
            RepositoryCallback<List<ExpenseRow>> callback) {
        executors.io().execute(() -> {
            // Nombres de los miembros para el subtítulo «Pagado por X».
            Map<Long, String> names = new HashMap<>();
            for (GroupDetail.Member member : membersOf(groupId)) {
                names.put(member.getUserId(), member.getName());
            }
            Map<Long, Category> categories = categoriesById();
            String text = filter.getText() == null
                    ? null : filter.getText().trim().toLowerCase(Locale.ROOT);

            List<ExpenseRow> rows = new ArrayList<>();
            for (Expense expense : expenseDao.getByGroup(groupId)) {
                if (payerId > 0 && expense.getPayerId() != payerId) {
                    continue;
                }
                if (filter.getCategoryId() > 0
                        && expense.getCategoryId() != filter.getCategoryId()) {
                    continue;
                }
                if (filter.getYearMonth() != null
                        && !expense.getDate().startsWith(filter.getYearMonth())) {
                    continue;
                }
                if (text != null && !text.isEmpty()
                        && !expense.getConcept().toLowerCase(Locale.ROOT).contains(text)) {
                    continue;
                }
                rows.add(expenseRow(expense, names, categories));
            }
            executors.main(() -> callback.onSuccess(rows));
        });
    }

    /** Fila de la lista para un gasto de grupo: «Pagado por X» e imagen de ticket o categoría. */
    private ExpenseRow expenseRow(Expense expense, Map<Long, String> names,
            Map<Long, Category> categories) {
        Category category = categories.get(expense.getCategoryId());
        String payer = nameOrUnknown(names, expense.getPayerId());
        String image = expense.getReceiptUrl() != null ? expense.getReceiptUrl()
                : (category != null ? category.getIconUrl() : null);
        return new ExpenseRow(expense.getId(), expense.getConcept(), expense.getDate(),
                appContext.getString(R.string.group_paid_by, payer),
                expense.getAmountCents(), expense.getAmountCents(), false, image);
    }

    /** Categorías por id para resolver el icono de los gastos sin foto de ticket. */
    private Map<Long, Category> categoriesById() {
        Map<Long, Category> categories = new HashMap<>();
        for (Category category : categoryDao.getAll()) {
            categories.put(category.getId(), category);
        }
        return categories;
    }

    /** Saldos de un grupo a partir de sus gastos y liquidaciones guardados en SQLite. */
    private Map<Long, Long> balances(long groupId, List<GroupMember> members) {
        List<Long> memberIds = new ArrayList<>();
        for (GroupMember member : members) {
            memberIds.add(member.getUserId());
        }
        return BalanceCalculator.balances(memberIds, expenseDataOf(groupId),
                settlementDataOf(groupId));
    }

    /** Datos mínimos de los gastos de un grupo para BalanceCalculator (común a saldos e historial). */
    private List<BalanceCalculator.ExpenseData> expenseDataOf(long groupId) {
        List<BalanceCalculator.ExpenseData> expenses = new ArrayList<>();
        for (Expense expense : expenseDao.getByGroup(groupId)) {
            Map<Long, Long> shares = new HashMap<>();
            if (expense.getSplits() != null) {
                for (ExpenseSplit split : expense.getSplits()) {
                    shares.put(split.getUserId(), split.getAmountCents());
                }
            }
            expenses.add(new BalanceCalculator.ExpenseData(expense.getPayerId(),
                    expense.getAmountCents(), shares));
        }
        return expenses;
    }

    /** Datos mínimos de las liquidaciones de un grupo para BalanceCalculator. */
    private List<BalanceCalculator.SettlementData> settlementDataOf(long groupId) {
        List<BalanceCalculator.SettlementData> settlements = new ArrayList<>();
        for (Settlement settlement : settlementDao.getByGroup(groupId)) {
            settlements.add(new BalanceCalculator.SettlementData(settlement.getFromUserId(),
                    settlement.getToUserId(), settlement.getAmountCents()));
        }
        return settlements;
    }

    /**
     * Saldo directo con cada persona del grupo (F24), sin incluirme a mí.
     * Orden: primero quien más me debe, después quien está en paz y al final a quien más le
     * debo (amountCents descendente). Lee de SQLite en segundo plano y devuelve la lista en
     * el hilo principal.
     */
    public void getPersonBalances(long groupId, RepositoryCallback<List<PersonBalance>> callback) {
        executors.io().execute(() -> {
            List<PersonBalance> people = personBalancesBlocking(groupId, null);
            // Collections.sort es estable: los empates conservan el orden por id de miembro.
            Collections.sort(people, (a, b) -> Long.compare(b.getAmountCents(), a.getAmountCents()));
            executors.main(() -> callback.onSuccess(people));
        });
    }

    /**
     * Saldo entre dos con cada otro miembro de un grupo, en el orden de los miembros (por id).
     * Lo usan la pestaña Saldos (groupName = null) e Inicio (con el nombre del grupo).
     * Bloqueante: llamar desde el executor.
     */
    private List<PersonBalance> personBalancesBlocking(long groupId, @Nullable String groupName) {
        long me = SessionManager.getInstance().getUserId();
        List<GroupDetail.Member> members = membersOf(groupId);
        List<Long> memberIds = new ArrayList<>();
        for (GroupDetail.Member member : members) {
            memberIds.add(member.getUserId());
        }
        Map<Long, Long> pairwise = BalanceCalculator.pairwise(me, memberIds,
                expenseDataOf(groupId), settlementDataOf(groupId));
        List<PersonBalance> people = new ArrayList<>();
        for (GroupDetail.Member member : members) {
            if (member.getUserId() == me) {
                continue;
            }
            Long amount = pairwise.get(member.getUserId());
            people.add(new PersonBalance(groupId, groupName, member.getUserId(), member.getName(),
                    member.getAvatarUrl(), amount == null ? 0L : amount));
        }
        return people;
    }

    /**
     * Lo que muestra Inicio de las deudas (F26), de TODOS mis grupos: las personas con las
     * que tengo un saldo distinto de 0 (con su grupo, de mayor a menor importe absoluto) y
     * mis {@link #HOME_LATEST_PAYMENTS} pagos más recientes. No depende del mes elegido en
     * Inicio: las deudas son las de hoy. Todo sale de SQLite, así que funciona sin conexión.
     */
    public void getHomeDebts(RepositoryCallback<HomeDebts> callback) {
        executors.io().execute(() -> {
            long me = SessionManager.getInstance().getUserId();
            List<PersonBalance> people = new ArrayList<>();
            List<SettlementRow> payments = new ArrayList<>();
            for (Group group : groupDao.getAll()) {
                for (PersonBalance person : personBalancesBlocking(group.getId(), group.getName())) {
                    if (person.getAmountCents() != 0) {
                        people.add(person);
                    }
                }
                for (SettlementRow row : paymentsBlocking(group.getId(), me, group.getName())) {
                    payments.add(row);
                }
            }
            // Primero las deudas más grandes, me deban o deba yo.
            Collections.sort(people, (a, b) ->
                    Long.compare(Math.abs(b.getAmountCents()), Math.abs(a.getAmountCents())));
            // Más recientes primero; si son del mismo día, el de id mayor (registrado después).
            Collections.sort(payments, (a, b) -> {
                int byDate = b.getDate().compareTo(a.getDate());
                return byDate != 0 ? byDate : Long.compare(b.getId(), a.getId());
            });
            List<SettlementRow> latest = new ArrayList<>(
                    payments.subList(0, Math.min(HOME_LATEST_PAYMENTS, payments.size())));
            HomeDebts result = new HomeDebts(people, latest);
            executors.main(() -> callback.onSuccess(result));
        });
    }

    /**
     * Historial entre mí y otra persona de un grupo (F24): saldo directo y, ordenados por
     * fecha descendente (y createdAt si empatan), los gastos que crearon la deuda y los pagos
     * entre los dos. Cada importe lleva el signo con que cuenta en el saldo, así que la suma
     * de la lista es igual al saldo con esa persona.
     */
    public void getPairHistory(long groupId, long otherUserId,
            RepositoryCallback<PairHistory> callback) {
        executors.io().execute(() -> {
            long me = SessionManager.getInstance().getUserId();
            List<GroupDetail.Member> members = membersOf(groupId);
            List<Long> memberIds = new ArrayList<>();
            String otherName = appContext.getString(R.string.unknown_user);
            for (GroupDetail.Member member : members) {
                memberIds.add(member.getUserId());
                if (member.getUserId() == otherUserId) {
                    otherName = member.getName();
                }
            }
            Map<Long, Long> pairwise = BalanceCalculator.pairwise(me, memberIds,
                    expenseDataOf(groupId), settlementDataOf(groupId));
            Long balance = pairwise.get(otherUserId);

            // Iconos de las categorías para los gastos que no tienen foto de ticket.
            Map<Long, Category> categories = new HashMap<>();
            for (Category category : categoryDao.getAll()) {
                categories.put(category.getId(), category);
            }
            List<TimedItem> timedItems = new ArrayList<>();
            for (Expense expense : expenseDao.getByGroup(groupId)) {
                long otherShare = shareOf(expense, otherUserId);
                long myShare = shareOf(expense, me);
                if (expense.getPayerId() == me && otherShare > 0) {
                    // Pagué yo: el otro me debe su parte (+).
                    String image = expenseImage(expense, categories);
                    PairHistory.Item item = new PairHistory.Item(PairHistory.Type.EXPENSE,
                            expense.getId(), expense.getDate(), expense.getConcept(),
                            appContext.getString(R.string.pair_subtitle_me_paid,
                                    Money.format(otherShare)),
                            otherShare, expense.getCreatedBy() == me, image);
                    timedItems.add(new TimedItem(item, expense.getCreatedAt()));
                } else if (expense.getPayerId() == otherUserId && myShare > 0) {
                    // Pagó el otro: le debo mi parte (-).
                    String image = expenseImage(expense, categories);
                    PairHistory.Item item = new PairHistory.Item(PairHistory.Type.EXPENSE,
                            expense.getId(), expense.getDate(), expense.getConcept(),
                            appContext.getString(R.string.pair_subtitle_other_paid, otherName,
                                    Money.format(myShare)),
                            -myShare, expense.getCreatedBy() == me, image);
                    timedItems.add(new TimedItem(item, expense.getCreatedAt()));
                }
            }
            for (Settlement settlement : settlementDao.getBetween(groupId, me, otherUserId)) {
                boolean iPaid = settlement.getFromUserId() == me;
                // Pago mío al otro: + (reduce lo que debo); del otro a mí: - (reduce lo que me debe).
                long amount = iPaid ? settlement.getAmountCents() : -settlement.getAmountCents();
                String title = appContext.getString(iPaid ? R.string.pair_item_paid_you
                        : R.string.pair_item_paid_me);
                String note = settlement.getNote() != null ? settlement.getNote() : "";
                PairHistory.Item item = new PairHistory.Item(PairHistory.Type.SETTLEMENT,
                        settlement.getId(), settlement.getDate(), title, note, amount,
                        settlement.getCreatedBy() == me, null);
                timedItems.add(new TimedItem(item, settlement.getCreatedAt()));
            }
            // Más reciente primero; si dos movimientos son del mismo día, por createdAt.
            Collections.sort(timedItems, (a, b) -> {
                int byDate = b.item.getDate().compareTo(a.item.getDate());
                return byDate != 0 ? byDate : Long.compare(b.createdAt, a.createdAt);
            });
            List<PairHistory.Item> items = new ArrayList<>();
            for (TimedItem timed : timedItems) {
                items.add(timed.item);
            }
            PairHistory history = new PairHistory(otherName,
                    balance == null ? 0L : balance, items);
            executors.main(() -> callback.onSuccess(history));
        });
    }

    /**
     * Historial de pagos (liquidaciones) de un grupo (F25): cada pago con los nombres ya
     * resueltos («Tú» para mí) y su nota. Ya vienen ordenados por fecha descendente desde el
     * DAO. Si personId > 0 solo se devuelven los pagos que pagó o recibió esa persona.
     * Lee de SQLite en segundo plano y entrega la lista en el hilo principal, así que el
     * historial se ve también sin conexión.
     */
    public void getPayments(long groupId, long personId,
            RepositoryCallback<List<SettlementRow>> callback) {
        executors.io().execute(() -> {
            List<SettlementRow> rows = paymentsBlocking(groupId, personId, null);
            executors.main(() -> callback.onSuccess(rows));
        });
    }

    /**
     * Pagos de un grupo con los nombres resueltos, del más reciente al más antiguo; si
     * personId > 0, solo los que pagó o recibió esa persona. groupName se copia en cada fila
     * (null en la pestaña Pagos; el nombre del grupo en Inicio). Bloqueante.
     */
    private List<SettlementRow> paymentsBlocking(long groupId, long personId,
            @Nullable String groupName) {
        long me = SessionManager.getInstance().getUserId();
        // Nombres de los miembros (el mío es «Tú») para resolver quién paga y quién recibe.
        Map<Long, String> names = new HashMap<>();
        for (GroupDetail.Member member : membersOf(groupId)) {
            names.put(member.getUserId(), member.getName());
        }
        List<SettlementRow> rows = new ArrayList<>();
        for (Settlement settlement : settlementDao.getByGroup(groupId)) {
            if (personId > 0 && settlement.getFromUserId() != personId
                    && settlement.getToUserId() != personId) {
                continue; // el filtro pide solo los pagos en los que participa esa persona
            }
            rows.add(new SettlementRow(settlement.getId(), settlement.getGroupId(), groupName,
                    settlement.getFromUserId(),
                    nameOrUnknown(names, settlement.getFromUserId()),
                    settlement.getToUserId(),
                    nameOrUnknown(names, settlement.getToUserId()),
                    settlement.getAmountCents(), settlement.getDate(), settlement.getNote(),
                    settlement.getCreatedBy() == me));
        }
        return rows;
    }

    /** Imagen de un gasto: foto del ticket o, si no tiene, icono de su categoría. */
    @Nullable
    private String expenseImage(Expense expense, Map<Long, Category> categories) {
        if (expense.getReceiptUrl() != null) {
            return expense.getReceiptUrl();
        }
        Category category = categories.get(expense.getCategoryId());
        return category != null ? category.getIconUrl() : null;
    }

    /** Parte de un usuario en un gasto (0 si no participa). */
    private static long shareOf(Expense expense, long userId) {
        if (expense.getSplits() == null) {
            return 0L;
        }
        for (ExpenseSplit split : expense.getSplits()) {
            if (split.getUserId() == userId) {
                return split.getAmountCents();
            }
        }
        return 0L;
    }

    /** Movimiento del historial con su fecha de creación para desempatar el orden. */
    private static final class TimedItem {
        final PairHistory.Item item;
        final long createdAt;

        TimedItem(PairHistory.Item item, long createdAt) {
            this.item = item;
            this.createdAt = createdAt;
        }
    }

    /**
     * Resumen de deudas de TODOS mis grupos para Inicio: [lo que me deben, lo que debo].
     * Bloqueante: llamar desde el executor.
     */
    long[] myTotalsBlocking() {
        long me = SessionManager.getInstance().getUserId();
        long owedToMe = 0;
        long iOwe = 0;
        for (Group group : groupDao.getAll()) {
            Long balance = balances(group.getId(), groupDao.getMembers(group.getId())).get(me);
            if (balance != null && balance > 0) {
                owedToMe += balance;
            } else if (balance != null && balance < 0) {
                iOwe -= balance;
            }
        }
        return new long[]{owedToMe, iOwe};
    }

    private List<GroupDetail.Member> membersOf(long groupId) {
        long me = SessionManager.getInstance().getUserId();
        List<GroupDetail.Member> members = new ArrayList<>();
        for (GroupMember member : groupDao.getMembers(groupId)) {
            // El usuario de SQLite da el nombre y la foto de perfil (también la mía).
            User user = userDao.getById(member.getUserId());
            String name;
            if (member.getUserId() == me) {
                name = appContext.getString(R.string.you);
            } else {
                name = user != null ? user.getName() : appContext.getString(R.string.unknown_user);
            }
            members.add(new GroupDetail.Member(member.getUserId(), name,
                    user != null ? user.getAvatarUrl() : null));
        }
        Collections.sort(members, (a, b) -> Long.compare(a.getUserId(), b.getUserId()));
        return members;
    }

    private String nameOrUnknown(Map<Long, String> names, long userId) {
        String name = names.get(userId);
        return name != null ? name : appContext.getString(R.string.unknown_user);
    }

    // ----------------------------------------------------------- escrituras (servidor)

    /** Crea (groupId = 0) o edita un grupo y lo guarda en SQLite. */
    public void saveGroup(long groupId, GroupRequest request, RepositoryCallback<Group> callback) {
        executors.io().execute(() -> {
            try {
                Response<Group> response = groupId > 0
                        ? RetrofitClient.API.updateGroup(groupId, request).execute()
                        : RetrofitClient.API.createGroup(request).execute();
                deliverGroup(response, callback);
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al guardar el grupo", e);
                deliverError(appContext.getString(R.string.needs_connection), callback);
            }
        });
    }

    /**
     * Nombra, cambia o quita (userId = null) al copropietario de un grupo (F29). Solo lo
     * puede hacer el creador: el servidor responde 403 si no lo es, 400 si el usuario no es
     * miembro o es el propio creador y 404 si el grupo no existe; en esos casos se entrega su
     * mensaje. Necesita conexión. Si va bien se guarda el grupo devuelto en SQLite, así que
     * la pantalla puede recargar y ver el cambio sin esperar a la próxima sincronización.
     */
    public void setCoOwner(long groupId, @Nullable Long userId,
            RepositoryCallback<Group> callback) {
        executors.io().execute(() -> {
            try {
                Response<Group> response = RetrofitClient.API
                        .setCoOwner(groupId, new CoOwnerRequest(userId)).execute();
                Group saved = response.body();
                if (response.isSuccessful() && saved != null) {
                    groupDao.upsert(saved);
                    executors.main(() -> callback.onSuccess(saved));
                } else {
                    deliverError(errorMessage(response), callback);
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al cambiar el copropietario", e);
                deliverError(appContext.getString(R.string.needs_connection), callback);
            }
        });
    }

    /** Se une a un grupo con su código de 6 dígitos. */
    public void join(String code, RepositoryCallback<Group> callback) {
        executors.io().execute(() -> {
            try {
                deliverGroup(RetrofitClient.API.joinGroup(new JoinGroupRequest(code)).execute(),
                        callback);
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al unirse al grupo", e);
                deliverError(appContext.getString(R.string.needs_connection), callback);
            }
        });
    }

    /** Registra una liquidación (quien paga o quien cobra) y la guarda en SQLite. */
    public void createSettlement(long groupId, SettlementRequest request,
            RepositoryCallback<Settlement> callback) {
        executors.io().execute(() -> {
            try {
                Response<Settlement> response =
                        RetrofitClient.API.createSettlement(groupId, request).execute();
                Settlement saved = response.body();
                if (response.isSuccessful() && saved != null) {
                    settlementDao.upsert(saved);
                    executors.main(() -> callback.onSuccess(saved));
                } else {
                    deliverError(errorMessage(response), callback);
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al registrar la liquidación", e);
                deliverError(appContext.getString(R.string.needs_connection), callback);
            }
        });
    }

    /**
     * Borra un pago en el servidor y, si va bien, también en SQLite (F25, especificación 6.6).
     * Solo puede borrarlo quien lo registró: el servidor responde 403 si no soy el creador y
     * 404 si ya no existe; en ambos casos se devuelve su mensaje. Necesita conexión, igual
     * que registrar un pago. El borrado deshace la liquidación, así que los saldos se
     * recalculan solos al leer de SQLite.
     */
    public void deleteSettlement(long settlementId, RepositoryCallback<Void> callback) {
        executors.io().execute(() -> {
            try {
                Response<Void> response =
                        RetrofitClient.API.deleteSettlement(settlementId).execute();
                if (response.isSuccessful()) {
                    // El servidor ya lo ha borrado: quitamos también la copia local.
                    settlementDao.delete(settlementId);
                    executors.main(() -> callback.onSuccess(null));
                } else {
                    deliverError(errorMessage(response), callback);
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al borrar la liquidación", e);
                deliverError(appContext.getString(R.string.needs_connection), callback);
            }
        });
    }

    private void deliverGroup(Response<Group> response, RepositoryCallback<Group> callback) {
        Group saved = response.body();
        if (response.isSuccessful() && saved != null) {
            groupDao.upsert(saved);
            // Sincronizamos ya para traer los miembros (y, al unirse, los gastos antiguos del
            // grupo): el servidor añade al creador / al nuevo miembro, SQLite aún no lo sabe.
            SyncRepository.getInstance(appContext).syncBlocking();
            executors.main(() -> callback.onSuccess(saved));
        } else {
            deliverError(errorMessage(response), callback);
        }
    }

    private <T> void deliverError(String message, RepositoryCallback<T> callback) {
        executors.main(() -> callback.onError(message));
    }

    private String errorMessage(Response<?> response) {
        String serverMessage = ApiErrors.message(response);
        return serverMessage != null ? serverMessage : appContext.getString(R.string.auth_error_server);
    }
}
