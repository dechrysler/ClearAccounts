package es.upm.clearaccounts.data.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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
import es.upm.clearaccounts.data.model.GroupType;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.SplitType;
import es.upm.clearaccounts.data.model.User;

/**
 * Tests instrumentados que prueban las tablas SQLite y los 5 DAOs en un dispositivo real.
 */
@RunWith(AndroidJUnit4.class)
public class SQLiteDaosInstrumentedTest {

    private ClearAccountsDbHelper dbHelper;
    private UserDao userDao;
    private CategoryDao categoryDao;
    private GroupDao groupDao;
    private ExpenseDao expenseDao;
    private SettlementDao settlementDao;

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        dbHelper = ClearAccountsDbHelper.getInstance(context);
        // Recreamos las tablas antes de cada test para partir siempre de una BD vacía.
        dbHelper.onUpgrade(dbHelper.getWritableDatabase(), 1, 1);

        userDao = new SQLiteUserDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
        groupDao = new SQLiteGroupDao(dbHelper);
        expenseDao = new SQLiteExpenseDao(dbHelper);
        settlementDao = new SQLiteSettlementDao(dbHelper);
    }

    @Test
    public void userAndCategoryCrudWorks() {
        userDao.upsert(new User(2L, "Pablo", "pablo@example.com", null, 100L));
        userDao.upsert(new User(1L, "Ana", "ana@example.com", "images/a.jpg", 200L));
        // Actualizamos Ana con el mismo id para comprobar el reemplazo.
        userDao.upsert(new User(1L, "Ana María", "ana@example.com", "images/a2.jpg", 300L));

        User ana = userDao.getById(1L);
        assertNotNull(ana);
        assertEquals("Ana María", ana.getName());
        assertEquals("images/a2.jpg", ana.getAvatarUrl());

        List<User> users = userDao.getAll();
        assertEquals(2, users.size());
        assertEquals("Ana María", users.get(0).getName());
        assertEquals("Pablo", users.get(1).getName());

        categoryDao.upsert(new Category(2L, "Restaurantes", "images/categories/r.png", "#E07A5F", 2));
        categoryDao.upsert(new Category(1L, "Alimentación", "images/categories/a.png", "#2A9D8F", 1));

        List<Category> categories = categoryDao.getAll();
        assertEquals(2, categories.size());
        assertEquals("Alimentación", categories.get(0).getName());
        assertEquals("Restaurantes", categories.get(1).getName());
    }

    @Test
    public void groupDeleteAlsoRemovesMembers() {
        Group group = new Group(10L, "Viaje a Sevilla", GroupType.TRIP, null,
                "482913", 1L, 2L, 1000L, 1000L, false);
        groupDao.upsert(group);
        groupDao.upsertMember(new GroupMember(10L, 1L, 1000L, 1000L));
        groupDao.upsertMember(new GroupMember(10L, 2L, 1100L, 1100L));

        Group loaded = groupDao.getById(10L);
        assertNotNull(loaded);
        assertEquals(GroupType.TRIP, loaded.getType());
        assertEquals(Long.valueOf(2L), loaded.getCoOwnerId());
        assertEquals(2, groupDao.getMembers(10L).size());

        groupDao.delete(10L);
        assertNull(groupDao.getById(10L));
        assertTrue(groupDao.getMembers(10L).isEmpty());
    }

    @Test
    public void expenseFiltersSplitsAndDeleteWork() {
        // Gasto personal mío en diciembre
        Expense personal = new Expense(1L, null, 7L, 7L, 1L, "Supermercado", "Semanal",
                3550L, "2026-12-05", PaymentMethod.CARD, null, null, null, 100L, 100L, false);

        // Gasto compartido en el que participo (usuario 7) en diciembre
        Expense sharedMine = new Expense(2L, 3L, 9L, 9L, 2L, "Cena", null,
                6000L, "2026-12-10", PaymentMethod.BIZUM, "images/t.jpg", SplitType.EQUAL,
                Arrays.asList(
                        new ExpenseSplit(7L, 3000L, null),
                        new ExpenseSplit(9L, 3000L, null)),
                200L, 200L, false);

        // Gasto compartido en el que NO participo (solo usuario 9) en noviembre
        Expense sharedOther = new Expense(3L, 3L, 9L, 9L, 2L, "Taxi", null,
                1500L, "2026-11-20", PaymentMethod.CASH, null, SplitType.EXACT,
                Collections.singletonList(new ExpenseSplit(9L, 1500L, null)),
                300L, 300L, false);

        expenseDao.upsert(personal);
        expenseDao.upsert(sharedMine);
        expenseDao.upsert(sharedOther);

        Expense loadedPersonal = expenseDao.getById(1L);
        assertNotNull(loadedPersonal);
        assertFalse(loadedPersonal.isShared());
        assertTrue(loadedPersonal.getSplits().isEmpty());

        Expense loadedShared = expenseDao.getById(2L);
        assertNotNull(loadedShared);
        assertTrue(loadedShared.isShared());
        assertEquals(2, loadedShared.getSplits().size());

        // En el grupo 3 están los dos gastos compartidos ordenados por fecha descendente.
        List<Expense> groupExpenses = expenseDao.getByGroup(3L);
        assertEquals(2, groupExpenses.size());
        assertEquals(2L, groupExpenses.get(0).getId());
        assertEquals(3L, groupExpenses.get(1).getId());

        // Visible para usuario 7: solo su personal (1) y el compartido donde tiene parte (2).
        List<Expense> visible = expenseDao.getAllVisible(7L);
        assertEquals(2, visible.size());
        assertEquals(2L, visible.get(0).getId());
        assertEquals(1L, visible.get(1).getId());

        // Filtro por mes: diciembre 2026 tiene 2 gastos visibles; noviembre 2026 tiene 0.
        assertEquals(2, expenseDao.getOfMonth(7L, 2026, 12).size());
        assertTrue(expenseDao.getOfMonth(7L, 2026, 11).isEmpty());

        // Borrar gasto compartido borra también sus partes.
        expenseDao.delete(2L);
        assertNull(expenseDao.getById(2L));
        assertEquals(1, expenseDao.getAllVisible(7L).size());
    }

    @Test
    public void settlementCrudWorks() {
        Settlement s1 = new Settlement(1L, 3L, 9L, 7L, 3000L, "2026-12-03", "Bizum",
                9L, 1000L, 1000L, false);
        Settlement s2 = new Settlement(2L, 3L, 7L, 9L, 1500L, "2026-12-08", null,
                7L, 2000L, 2000L, false);

        settlementDao.upsert(s1);
        settlementDao.upsert(s2);

        List<Settlement> list = settlementDao.getByGroup(3L);
        assertEquals(2, list.size());
        assertEquals(2L, list.get(0).getId());
        assertEquals(1L, list.get(1).getId());

        settlementDao.delete(1L);
        assertNull(settlementDao.getById(1L));
        assertEquals(1, settlementDao.getByGroup(3L).size());
    }
}
