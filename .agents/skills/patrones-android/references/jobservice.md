# JobService + JobScheduler

Sesión 9. Requisito opcional «actualizaciones automáticas desde el servidor con un JobService» (2 puntos). **No usar WorkManager**: aunque el profesor lo recomienda en general, la rúbrica pide JobService.

## Manifest

```xml
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />  <!-- para setPersisted(true) -->
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

<application …>
    <service
        android:name=".sync.SyncJobService"
        android:exported="false"
        android:permission="android.permission.BIND_JOB_SERVICE" />
</application>
```

## JobUtils

```java
/** Programa y cancela los trabajos de sincronización. Clase de utilidades: no se instancia. */
public final class JobUtils {
    public static final int JOB_ID_PERIODIC = 1001;
    public static final int JOB_ID_NOW = 1002;
    private static final String TAG = "JobUtils";

    private JobUtils() { }

    /** Sincronización periódica: cada 15 minutos (el mínimo que permite Android) y solo con red. */
    public static void schedulePeriodicSync(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(JOB_ID_PERIODIC) != null) return; // ya estaba programado
        JobInfo job = new JobInfo.Builder(JOB_ID_PERIODIC, new ComponentName(context, SyncJobService.class))
                .setPeriodic(15 * 60 * 1000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true) // sobrevive a reinicios del móvil (RECEIVE_BOOT_COMPLETED)
                .build();
        int result = scheduler.schedule(job);
        Log.i(TAG, result == JobScheduler.RESULT_SUCCESS ? "Job periódico programado" : "No se pudo programar el job");
    }

    /** «Sincronizar ahora»: un trabajo de una sola vez, lo antes posible. No se mezcla con setPeriodic. */
    public static void scheduleSyncNow(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo job = new JobInfo.Builder(JOB_ID_NOW, new ComponentName(context, SyncJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(5 * 1000L) // como muy tarde en 5 s
                .build();
        scheduler.schedule(job);
    }

    /** Al cerrar sesión. */
    public static void cancelAll(Context context) {
        context.getSystemService(JobScheduler.class).cancelAll();
    }
}
```

## SyncJobService

```java
/**
 * Trabajo de sincronización que lanza Android (JobScheduler).
 * onStartJob se ejecuta en el HILO PRINCIPAL: el trabajo de red se manda a otro hilo.
 */
public class SyncJobService extends JobService {
    private static final String TAG = "SyncJobService";
    private Future<?> running;

    @Override
    public boolean onStartJob(JobParameters params) {
        Log.i(TAG, "Empieza la sincronización (job " + params.getJobId() + ")");
        running = AppExecutors.get().io().submit(() -> {
            // syncBlocking(): descarga /api/sync, guarda en SQLite y lanza las notificaciones
            boolean ok = SyncRepository.getInstance(getApplicationContext()).syncBlocking();
            jobFinished(params, !ok); // si falla, que Android lo reintente más tarde
        });
        return true; // true = el trabajo sigue en otro hilo; avisaremos con jobFinished
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Android nos para (por ejemplo, se ha ido la red)
        if (running != null) running.cancel(true);
        return true; // volver a programarlo
    }
}
```

## Cuándo se llama

- Tras iniciar sesión y al abrir la app: `JobUtils.schedulePeriodicSync(context)`.
- Botón «Sincronizar ahora» del Perfil: `JobUtils.scheduleSyncNow(context)`.
- Al cerrar sesión: `JobUtils.cancelAll(context)`.

## Demo y pruebas

El periodo mínimo es de 15 minutos y Android decide el momento exacto. Para forzar el job en la demo:

```bash
adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001
```

Para ver los jobs programados: `adb shell dumpsys jobscheduler | findstr clearaccounts` (Windows) o `| grep clearaccounts`.
