package es.upm.clearaccounts.notifications;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import es.upm.clearaccounts.ExpenseDetailActivity;
import es.upm.clearaccounts.GroupDetailActivity;
import es.upm.clearaccounts.R;

/**
 * Crea los canales de notificación y muestra las notificaciones de la app
 * (requisito mínimo «uso de notificaciones»; patrón NotificationHandler del curso).
 *
 * Extiende ContextWrapper para poder usar getString(), getSystemService()… directamente.
 * Desde Android 8 cada notificación pertenece a un canal, que el usuario puede silenciar
 * por separado en los ajustes del sistema.
 */
public class NotificationHandler extends ContextWrapper {

    public static final String CHANNEL_SHARED_EXPENSES = "shared_expenses";
    public static final String CHANNEL_SETTLEMENTS = "settlements";
    /** Etiquetas: con (etiqueta, id) cada gasto o pago tiene su propia notificación. */
    private static final String TAG_EXPENSE = "expense";
    private static final String TAG_SETTLEMENT = "settlement";

    private NotificationManager manager;

    public NotificationHandler(Context base) {
        super(base);
        createChannels(); // crear un canal que ya existe no hace nada
    }

    private NotificationManager getManager() {
        if (manager == null) {
            manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        }
        return manager;
    }

    private void createChannels() {
        getManager().createNotificationChannel(new NotificationChannel(CHANNEL_SHARED_EXPENSES,
                getString(R.string.channel_shared_expenses), NotificationManager.IMPORTANCE_HIGH));
        getManager().createNotificationChannel(new NotificationChannel(CHANNEL_SETTLEMENTS,
                getString(R.string.channel_settlements), NotificationManager.IMPORTANCE_DEFAULT));
    }

    /** «Ana ha añadido "Hotel" (240,00 €) en Viaje a Sevilla. Tu parte: 60,00 €». Al pulsar, abre el gasto. */
    public void notifySharedExpense(long expenseId, String title, String text) {
        Intent intent = new Intent(this, ExpenseDetailActivity.class)
                .putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, expenseId);
        show(CHANNEL_SHARED_EXPENSES, TAG_EXPENSE, expenseId, title, text, intent);
    }

    /** «Pablo te ha pagado 30,00 € en Viaje a Sevilla». Al pulsar, abre el grupo. */
    public void notifySettlement(long settlementId, long groupId, String title, String text) {
        Intent intent = new Intent(this, GroupDetailActivity.class)
                .putExtra(GroupDetailActivity.EXTRA_GROUP_ID, groupId);
        show(CHANNEL_SETTLEMENTS, TAG_SETTLEMENT, settlementId, title, text, intent);
    }

    private void show(String channel, String tag, long id, String title, String text, Intent intent) {
        if (!canNotify()) {
            return;
        }
        // PendingIntent: el sistema abrirá la pantalla por nosotros cuando se pulse la
        // notificación. FLAG_IMMUTABLE es obligatorio desde Android 12.
        PendingIntent pendingIntent = PendingIntent.getActivity(this, (int) id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(this, channel)
                .setSmallIcon(R.drawable.ic_receipt)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true) // desaparece al pulsarla
                .build();
        getManager().notify(tag, (int) id, notification);
    }

    /** En Android 13+ sin el permiso POST_NOTIFICATIONS no se puede mostrar nada. */
    private boolean canNotify() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Borra todas las notificaciones de la app (al cerrar sesión). */
    public void cancelAll() {
        getManager().cancelAll();
    }
}
