package es.upm.clearaccounts.data.repository;

import android.content.Context;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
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

    private static ExpenseRepository instance;

    private final ExpenseDao expenseDao;
    private final CategoryDao categoryDao;
    private final GroupDao groupDao;
    private final AppExecutors executors = AppExecutors.get();

    public static synchronized ExpenseRepository getInstance(Context context) {
        if (instance == null) {
            instance = new ExpenseRepository(context.getApplicationContext());
        }
        return instance;
    }

    private ExpenseRepository(Context appContext) {
        ClearAccountsDbHelper dbHelper = ClearAccountsDbHelper.getInstance(appContext);
        expenseDao = new SQLiteExpenseDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
        groupDao = new SQLiteGroupDao(dbHelper);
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

    /** Todas las categorías, ordenadas como las sirve el servidor (para desplegables). */
    public void getCategories(RepositoryCallback<List<Category>> callback) {
        executors.io().execute(() -> {
            List<Category> categories = categoryDao.getAll();
            executors.main(() -> callback.onSuccess(categories));
        });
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
