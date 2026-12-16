package es.upm.clearaccounts.sync;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

/**
 * Programa y cancela los trabajos de sincronización con JobScheduler (sesión 9).
 * Clase de utilidades: no se instancia.
 */
public final class JobUtils {

    /** Job periódico (cada 15 min). Para forzarlo en la demo:
     *  adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001 */
    public static final int JOB_ID_PERIODIC = 1001;
    /** Job puntual de «Sincronizar ahora». */
    public static final int JOB_ID_NOW = 1002;
    private static final String TAG = "JobUtils";
    /** 15 minutos: el mínimo que permite Android para un job periódico. */
    private static final long PERIOD_MS = 15 * 60 * 1000L;

    private JobUtils() {
    }

    /**
     * Programa la sincronización periódica: cada 15 minutos y solo con red. Android decide
     * el momento exacto dentro de cada periodo (agrupa trabajos para ahorrar batería).
     */
    public static void schedulePeriodicSync(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(JOB_ID_PERIODIC) != null) {
            return; // ya estaba programado
        }
        JobInfo job = new JobInfo.Builder(JOB_ID_PERIODIC,
                new ComponentName(context, SyncJobService.class))
                .setPeriodic(PERIOD_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true) // sobrevive a reinicios del móvil (RECEIVE_BOOT_COMPLETED)
                .build();
        int result = scheduler.schedule(job);
        Log.i(TAG, result == JobScheduler.RESULT_SUCCESS
                ? "Sincronización periódica programada" : "No se pudo programar el job");
    }

    /** «Sincronizar ahora»: un job de una sola vez, lo antes posible y con red. */
    public static void scheduleSyncNow(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        JobInfo job = new JobInfo.Builder(JOB_ID_NOW,
                new ComponentName(context, SyncJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(5 * 1000L) // como muy tarde en 5 segundos
                .build();
        scheduler.schedule(job);
    }

    /** Al cerrar sesión: no se sincroniza nada más. */
    public static void cancelAll(Context context) {
        context.getSystemService(JobScheduler.class).cancelAll();
    }
}
