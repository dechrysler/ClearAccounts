package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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
import es.upm.clearaccounts.data.remote.dto.GroupRequest;
import es.upm.clearaccounts.data.remote.dto.JoinGroupRequest;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.domain.BalanceCalculator;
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
        Map<Long, Category> categories = new HashMap<>();
        for (Category category : categoryDao.getAll()) {
            categories.put(category.getId(), category);
        }
        List<ExpenseRow> rows = new ArrayList<>();
        long total = 0;
        for (Expense expense : expenseDao.getByGroup(groupId)) {
            total += expense.getAmountCents();
            Category category = categories.get(expense.getCategoryId());
            String payer = nameOrUnknown(names, expense.getPayerId());
            String image = expense.getReceiptUrl() != null ? expense.getReceiptUrl()
                    : (category != null ? category.getIconUrl() : null);
            rows.add(new ExpenseRow(expense.getId(), expense.getConcept(), expense.getDate(),
                    appContext.getString(R.string.group_paid_by, payer),
                    expense.getAmountCents(), expense.getAmountCents(), false, image));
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
                myBalance == null ? 0L : myBalance, group.getCreatedBy() == me);
    }

    /** Saldos de un grupo a partir de sus gastos y liquidaciones guardados en SQLite. */
    private Map<Long, Long> balances(long groupId, List<GroupMember> members) {
        List<Long> memberIds = new ArrayList<>();
        for (GroupMember member : members) {
            memberIds.add(member.getUserId());
        }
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
        List<BalanceCalculator.SettlementData> settlements = new ArrayList<>();
        for (Settlement settlement : settlementDao.getByGroup(groupId)) {
            settlements.add(new BalanceCalculator.SettlementData(settlement.getFromUserId(),
                    settlement.getToUserId(), settlement.getAmountCents()));
        }
        return BalanceCalculator.balances(memberIds, expenses, settlements);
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
