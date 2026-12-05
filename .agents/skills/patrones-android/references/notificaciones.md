# Notificaciones

Página «Notificaciones paso a paso» del curso. Requisito mínimo «uso de notificaciones». Reglas de cuándo notificar: especificación 6.11.

## NotificationHandler

```java
/**
 * Crea los canales de notificación y construye las notificaciones de la app.
 * Extiende ContextWrapper (patrón del curso) para tener getString(), getSystemService()…
 */
public class NotificationHandler extends ContextWrapper {
    public static final String CHANNEL_SHARED_EXPENSES = "shared_expenses";
    public static final String CHANNEL_SETTLEMENTS = "settlements";
    public static final String CHANNEL_BUDGET = "budget";
    private static final String TAG_EXPENSE = "expense";
    private static final String TAG_SETTLEMENT = "settlement";

    private NotificationManager manager;

    public NotificationHandler(Context base) {
        super(base);
        createChannels(); // crear un canal que ya existe no hace nada
    }

    private NotificationManager getManager() {
        if (manager == null) manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        return manager;
    }

    private void createChannels() {
        getManager().createNotificationChannel(new NotificationChannel(CHANNEL_SHARED_EXPENSES,
                getString(R.string.channel_shared_expenses), NotificationManager.IMPORTANCE_HIGH));
        getManager().createNotificationChannel(new NotificationChannel(CHANNEL_SETTLEMENTS,
                getString(R.string.channel_settlements), NotificationManager.IMPORTANCE_DEFAULT));
        getManager().createNotificationChannel(new NotificationChannel(CHANNEL_BUDGET,
                getString(R.string.channel_budget), NotificationManager.IMPORTANCE_DEFAULT));
    }

    /** «Ana ha añadido "Hotel" (240,00 €) en Viaje a Sevilla. Tu parte: 60,00 €». Al pulsar, abre el detalle. */
    public void notifyNewSharedExpense(long expenseId, String title, String text) {
        if (!canNotify()) return;
        Intent intent = new Intent(this, ExpenseDetailActivity.class)
                .putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, expenseId);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, (int) expenseId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(this, CHANNEL_SHARED_EXPENSES)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true) // desaparece al pulsarla
                .build();
        // Etiqueta + id del gasto: si llega otra vez el mismo gasto, se reemplaza en vez de duplicarse
        getManager().notify(TAG_EXPENSE, (int) expenseId, notification);
    }

    /** En Android 13+ sin el permiso POST_NOTIFICATIONS no se muestra nada: se comprueba antes. */
    private boolean canNotify() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Al cerrar sesión. */
    public void cancelAll() {
        getManager().cancelAll();
    }
}
```

Los canales se crean al arrancar la app (`new NotificationHandler(this)` en `ClearAccountsApp.onCreate()`).

## Pedir el permiso (Android 13+) en MainActivity

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

```java
private final ActivityResultLauncher<String> notificationPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            if (!granted) {
                Toast.makeText(this, R.string.notifications_denied, Toast.LENGTH_LONG).show();
            }
        });

/** Se llama en onCreate de MainActivity. Si se deniega, la app sigue funcionando sin notificaciones. */
private void askNotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }
}
```

## Qué notificar (ChangeNotifier)

Tras cada sincronización, `ChangeNotifier` recibe lo que ha llegado nuevo y, para el usuario actual:
- gasto compartido **creado por otro** en el que tengo parte → `notifyNewSharedExpense`;
- liquidación **registrada por otro** en la que pago o cobro → notificación de liquidación;
- respetando las preferencias de Perfil (`settings_prefs`). Nunca se notifica lo que ha hecho uno mismo.
