package es.upm.clearaccounts.sync;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

import java.util.concurrent.Future;

import es.upm.clearaccounts.data.repository.AppExecutors;
import es.upm.clearaccounts.data.repository.SyncRepository;
import es.upm.clearaccounts.data.repository.SyncResult;

/**
 * Actualizaciones automáticas desde el servidor con un JobService (opcional de la rúbrica,
 * 2 puntos). Android lo arranca según lo programado en {@link JobUtils}.
 *
 * onStartJob se ejecuta en el HILO PRINCIPAL: el trabajo de red se manda a otro hilo,
 * se devuelve true («sigo trabajando») y se avisa al terminar con jobFinished().
 * La sincronización también lanza las notificaciones de lo nuevo (ChangeNotifier).
 */
public class SyncJobService extends JobService {

    private static final String TAG = "SyncJobService";
    private Future<?> running;

    @Override
    public boolean onStartJob(JobParameters params) {
        Log.i(TAG, "Empieza la sincronización (job " + params.getJobId() + ")");
        running = AppExecutors.get().io().submit(() -> {
            SyncResult result = SyncRepository.getInstance(getApplicationContext()).syncBlocking();
            Log.i(TAG, "Sincronización terminada: " + result.getStatus());
            // Si no hubo conexión, que Android lo reintente más tarde.
            boolean reschedule = result.getStatus() == SyncResult.Status.NO_CONNECTION;
            jobFinished(params, reschedule);
        });
        return true; // el trabajo continúa en otro hilo
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Android nos para (por ejemplo, se ha perdido la red): cancelamos y pedimos reintento.
        if (running != null) {
            running.cancel(true);
        }
        return true;
    }
}
