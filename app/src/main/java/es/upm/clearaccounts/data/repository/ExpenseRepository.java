package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.ExpenseRequest;
import retrofit2.Response;
import es.upm.clearaccounts.data.local.dao.CategoryDao;
import es.upm.clearaccounts.data.local.dao.ExpenseDao;
import es.upm.clearaccounts.data.local.dao.GroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteCategoryDao;
import es.upm.clearaccounts.data.local.dao.SQLiteExpenseDao;
import es.upm.clearaccounts.data.local.dao.SQLiteGroupDao;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.session.SessionManager;

/**
 * Acceso a los gastos para las pantallas.
 *
 * Las LECTURAS salen siempre de SQLite (por eso funcionan sin conexión). Todo el trabajo
 * se hace en el executor y el resultado llega por {@link RepositoryCallback} en el hilo
 * principal (patrón de la sesión 8b).
 */
public final class ExpenseRepository {

    private static final String TAG = "ExpenseRepository";
    private static ExpenseRepository instance;

    private final Context appContext;
    private final ExpenseDao expenseDao;
    private final CategoryDao categoryDao;
    private final GroupDao groupDao;
    private final UserDao userDao;
    private final AppExecutors executors = AppExecutors.get();

    public static synchronized ExpenseRepository getInstance(Context context) {
        if (instance == null) {
            instance = new ExpenseRepository(context.getApplicationContext());
        }
        return instance;
    }

    private ExpenseRepository(Context appContext) {
        this.appContext = appContext;
        ClearAccountsDbHelper dbHelper = ClearAccountsDbHelper.getInstance(appContext);
        expenseDao = new SQLiteExpenseDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
        groupDao = new SQLiteGroupDao(dbHelper);
        userDao = new SQLiteUserDao(dbHelper);
    }

    /** Filas de la lista de gastos que cumplen el filtro, de la más reciente a la más antigua. */
    public void getRows(ExpenseFilter filter, RepositoryCallback<List<ExpenseRow>> callback) {
        executors.io().execute(() -> {
            List<ExpenseRow> rows = getRowsBlocking(filter);
            executors.main(() -> callback.onSuccess(rows));
        });
    }

    /** Versión bloqueante de {@link #getRows}: la reutiliza el resumen de Inicio. */
    List<ExpenseRow> getRowsBlocking(ExpenseFilter filter) {
        long me = SessionManager.getInstance().getUserId();
        Map<Long, Category> categories = categoriesById();
        Map<Long, Group> groups = groupsById();
        String text = filter.getText() == null
                ? null : filter.getText().trim().toLowerCase(Locale.ROOT);

        List<ExpenseRow> rows = new ArrayList<>();
        for (Expense expense : expenseDao.getAllVisible(me)) {
            if (!matches(expense, filter, text)) {
                continue;
            }
            rows.add(toRow(expense, me, categories, groups));
        }
        return rows;
    }

    /**
     * Resumen del mes (yyyy-MM) para Inicio: mi gasto total, por categoría, los últimos
     * movimientos y el saldo de deudas de todos mis grupos. Todo sale de SQLite.
     */
    public void getMonthSummary(String yearMonth, RepositoryCallback<MonthSummary> callback) {
        executors.io().execute(() -> {
            long me = SessionManager.getInstance().getUserId();
            Map<Long, Category> categories = categoriesById();
            Map<Long, Long> byCategory = new HashMap<>();
            long total = 0;
            for (Expense expense : expenseDao.getAllVisible(me)) {
                if (!expense.getDate().startsWith(yearMonth)) {
                    continue;
                }
                long mine = myShareCents(expense, me);
                total += mine;
                Long current = byCategory.get(expense.getCategoryId());
                byCategory.put(expense.getCategoryId(), (current == null ? 0L : current) + mine);
            }
            List<MonthSummary.Slice> slices = new ArrayList<>();
            for (Map.Entry<Long, Long> entry : byCategory.entrySet()) {
                if (entry.getValue() <= 0) {
                    continue;
                }
                Category category = categories.get(entry.getKey());
                slices.add(new MonthSummary.Slice(
                        category != null ? category.getName() : "",
                        category != null ? category.getColorHex() : "#9E9E9E",
                        entry.getValue()));
            }
            slices.sort((a, b) -> Long.compare(b.getAmountCents(), a.getAmountCents()));

            List<ExpenseRow> monthRows = getRowsBlocking(
                    new ExpenseFilter(null, yearMonth, 0, ExpenseFilter.Type.ALL));
            List<ExpenseRow> latest = monthRows.subList(0, Math.min(5, monthRows.size()));
            long[] debts = GroupRepository.getInstance(appContext).myTotalsBlocking();

            MonthSummary summary = new MonthSummary(total, slices, new ArrayList<>(latest),
                    debts[0], debts[1]);
            executors.main(() -> callback.onSuccess(summary));
        });
    }

    /** Todas las categorías, ordenadas como las sirve el servidor (para desplegables). */
    public void getCategories(RepositoryCallback<List<Category>> callback) {
        executors.io().execute(() -> {
            List<Category> categories = categoryDao.getAll();
            executors.main(() -> callback.onSuccess(categories));
        });
    }

    /**
     * Detalle de un gasto con los nombres ya resueltos. Devuelve null en onSuccess si el
     * gasto ya no existe en SQLite (p. ej. lo borró otra persona y se acaba de sincronizar).
     */
    public void getDetail(long expenseId, RepositoryCallback<ExpenseDetail> callback) {
        executors.io().execute(() -> {
            ExpenseDetail detail = getDetailBlocking(expenseId);
            executors.main(() -> callback.onSuccess(detail));
        });
    }

    @Nullable
    private ExpenseDetail getDetailBlocking(long expenseId) {
        Expense expense = expenseDao.getById(expenseId);
        if (expense == null) {
            return null;
        }
        long me = SessionManager.getInstance().getUserId();
        Category category = categoryDao.getById(expense.getCategoryId());
        Group group = expense.getGroupId() != null ? groupDao.getById(expense.getGroupId()) : null;

        List<ExpenseDetail.SplitLine> lines = new ArrayList<>();
        if (expense.getSplits() != null) {
            for (ExpenseSplit split : expense.getSplits()) {
                lines.add(new ExpenseDetail.SplitLine(split.getUserId(),
                        userName(split.getUserId(), me), split.getAmountCents(),
                        split.getPercentBp()));
            }
        }
        return new ExpenseDetail(expense,
                category != null ? category.getName() : "",
                category != null ? category.getIconUrl() : null,
                group != null ? group.getName() : null,
                userName(expense.getPayerId(), me),
                userName(expense.getCreatedBy(), me),
                lines,
                expense.getCreatedBy() == me);
    }

    /** Nombre de un usuario para mostrar; «Tú» si es el usuario actual. */
    String userName(long userId, long me) {
        if (userId == me) {
            return appContext.getString(R.string.you);
        }
        User user = userDao.getById(userId);
        return user != null ? user.getName() : appContext.getString(R.string.unknown_user);
    }

    /** Gasto tal cual está en SQLite (para rellenar el formulario de edición). */
    public void getExpense(long expenseId, RepositoryCallback<Expense> callback) {
        executors.io().execute(() -> {
            Expense expense = expenseDao.getById(expenseId);
            executors.main(() -> callback.onSuccess(expense));
        });
    }

    /**
     * Crea (expenseId = 0) o edita un gasto en el servidor y, si va bien, guarda la
     * respuesta en SQLite. Las escrituras necesitan conexión (especificación 6.9).
     */
    public void saveExpense(long expenseId, ExpenseRequest request,
            RepositoryCallback<Expense> callback) {
        executors.io().execute(() -> {
            try {
                Response<Expense> response = expenseId > 0
                        ? RetrofitClient.API.updateExpense(expenseId, request).execute()
                        : RetrofitClient.API.createExpense(request).execute();
                Expense saved = response.body();
                if (response.isSuccessful() && saved != null) {
                    expenseDao.upsert(saved);
                    executors.main(() -> callback.onSuccess(saved));
                } else {
                    String message = errorMessage(response);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al guardar el gasto", e);
                String message = appContext.getString(R.string.needs_connection);
                executors.main(() -> callback.onError(message));
            }
        });
    }

    /** Borra un gasto en el servidor y, si va bien, también en SQLite. */
    public void deleteExpense(long expenseId, RepositoryCallback<Void> callback) {
        executors.io().execute(() -> {
            try {
                Response<Void> response = RetrofitClient.API.deleteExpense(expenseId).execute();
                if (response.isSuccessful()) {
                    expenseDao.delete(expenseId);
                    executors.main(() -> callback.onSuccess(null));
                } else {
                    String message = errorMessage(response);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al borrar el gasto", e);
                String message = appContext.getString(R.string.needs_connection);
                executors.main(() -> callback.onError(message));
            }
        });
    }

    private String errorMessage(Response<?> response) {
        String serverMessage = ApiErrors.message(response);
        return serverMessage != null ? serverMessage : appContext.getString(R.string.auth_error_server);
    }

    private static boolean matches(Expense expense, ExpenseFilter filter, @Nullable String text) {
        if (filter.getType() == ExpenseFilter.Type.PERSONAL && expense.isShared()) {
            return false;
        }
        if (filter.getType() == ExpenseFilter.Type.SHARED && !expense.isShared()) {
            return false;
        }
        if (filter.getCategoryId() > 0 && expense.getCategoryId() != filter.getCategoryId()) {
            return false;
        }
        if (filter.getYearMonth() != null && !expense.getDate().startsWith(filter.getYearMonth())) {
            return false;
        }
        return text == null || text.isEmpty()
                || expense.getConcept().toLowerCase(Locale.ROOT).contains(text);
    }

    private static ExpenseRow toRow(Expense expense, long me, Map<Long, Category> categories,
            Map<Long, Group> groups) {
        Category category = categories.get(expense.getCategoryId());
        String subtitle = category != null ? category.getName() : "";
        if (expense.isShared()) {
            Group group = groups.get(expense.getGroupId());
            if (group != null) {
                subtitle = subtitle.isEmpty() ? group.getName() : subtitle + " · " + group.getName();
            }
        }
        String image = expense.getReceiptUrl() != null
                ? expense.getReceiptUrl()
                : (category != null ? category.getIconUrl() : null);
        return new ExpenseRow(expense.getId(), expense.getConcept(), expense.getDate(), subtitle,
                myShareCents(expense, me), expense.getAmountCents(), expense.isShared(), image);
    }

    /**
     * Lo que me corresponde de un gasto: todo si es personal; en uno compartido, mi parte
     * (0 si no participo). Lo que adelanto por otros NO es gasto mío (especificación 6.4).
     */
    public static long myShareCents(Expense expense, long me) {
        if (!expense.isShared()) {
            return expense.getAmountCents();
        }
        if (expense.getSplits() != null) {
            for (ExpenseSplit split : expense.getSplits()) {
                if (split.getUserId() == me) {
                    return split.getAmountCents();
                }
            }
        }
        return 0L;
    }

    private Map<Long, Category> categoriesById() {
        Map<Long, Category> map = new HashMap<>();
        for (Category category : categoryDao.getAll()) {
            map.put(category.getId(), category);
        }
        return map;
    }

    private Map<Long, Group> groupsById() {
        Map<Long, Group> map = new HashMap<>();
        for (Group group : groupDao.getAll()) {
            map.put(group.getId(), group);
        }
        return map;
    }
}
