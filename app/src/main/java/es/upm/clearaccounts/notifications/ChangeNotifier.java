package es.upm.clearaccounts.notifications;

import android.content.Context;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.GroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteGroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.SyncResult;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.Settings;

/**
 * Convierte las novedades de una sincronización en notificaciones (especificación 6.11):
 * - gasto compartido nuevo, creado por otra persona, en el que tengo parte;
 * - liquidación nueva, registrada por otra persona, en la que pago o cobro.
 * Respeta las preferencias de Perfil y nunca avisa de lo que ha hecho uno mismo
 * (eso ya lo filtra SyncRepository). Se llama en segundo plano tras sincronizar.
 */
public final class ChangeNotifier {

    private ChangeNotifier() {
    }

    public static void notify(Context context, SyncResult result) {
        if (!result.isOk()) {
            return;
        }
        Context app = context.getApplicationContext();
        NotificationHandler handler = new NotificationHandler(app);
        ClearAccountsDbHelper dbHelper = ClearAccountsDbHelper.getInstance(app);
        UserDao userDao = new SQLiteUserDao(dbHelper);
        GroupDao groupDao = new SQLiteGroupDao(dbHelper);
        long me = SessionManager.getInstance().getUserId();

        if (Settings.notifySharedExpenses(app)) {
            for (Expense expense : result.getNewSharedExpenses()) {
                String author = name(userDao, expense.getCreatedBy(), app);
                String group = groupName(groupDao, expense.getGroupId());
                String text = app.getString(R.string.notif_shared_expense_text, author,
                        expense.getConcept(), Money.format(expense.getAmountCents()), group,
                        Money.format(ExpenseRepository.myShareCents(expense, me)));
                handler.notifySharedExpense(expense.getId(),
                        app.getString(R.string.notif_shared_expense_title), text);
            }
        }
        if (Settings.notifySettlements(app)) {
            for (Settlement settlement : result.getNewSettlements()) {
                String group = groupName(groupDao, settlement.getGroupId());
                String amount = Money.format(settlement.getAmountCents());
                String text = settlement.getToUserId() == me
                        ? app.getString(R.string.notif_settlement_received,
                                name(userDao, settlement.getFromUserId(), app), amount, group)
                        : app.getString(R.string.notif_settlement_registered,
                                name(userDao, settlement.getToUserId(), app), amount, group);
                handler.notifySettlement(settlement.getId(), settlement.getGroupId(),
                        app.getString(R.string.notif_settlement_title), text);
            }
        }
    }

    private static String name(UserDao userDao, long userId, Context context) {
        User user = userDao.getById(userId);
        return user != null ? user.getName() : context.getString(R.string.unknown_user);
    }

    private static String groupName(GroupDao groupDao, Long groupId) {
        if (groupId == null) {
            return "";
        }
        Group group = groupDao.getById(groupId);
        return group != null ? group.getName() : "";
    }
}
