package es.upm.clearaccounts.session;

import android.app.Activity;
import android.content.Context;

import es.upm.clearaccounts.MainActivity;
import es.upm.clearaccounts.data.repository.AppExecutors;
import es.upm.clearaccounts.data.repository.SyncRepository;
import es.upm.clearaccounts.notifications.NotificationHandler;
import es.upm.clearaccounts.sync.JobUtils;
import es.upm.clearaccounts.util.Settings;

/**
 * Acciones de sesión que afectan a toda la app.
 *
 * Cerrar sesión no es solo borrar el token: también hay que borrar los datos del usuario
 * que quedaron en el móvil (SQLite e imágenes), para que la siguiente persona que inicie
 * sesión no vea nada del anterior.
 */
public final class SessionActions {

    private SessionActions() {
    }

    /**
     * Cierra la sesión y vuelve al login.
     *
     * El token se borra YA (en este hilo), antes de abrir el login: si no, LoginActivity
     * podría ver todavía la sesión guardada y volver a entrar sola. El borrado de la base de
     * datos y de las imágenes va en segundo plano porque toca el disco.
     * No hace falta llamar al servidor: con JWT el cierre de sesión es borrar el token aquí.
     */
    public static void logout(Activity activity) {
        Context appContext = activity.getApplicationContext();
        SessionManager.getInstance().clear();
        // Sin sesión no hay que sincronizar ni dejar avisos del usuario anterior.
        JobUtils.cancelAll(appContext);
        new NotificationHandler(appContext).cancelAll();
        Settings.clearUserPrefs(appContext);
        AppExecutors.get().io().execute(() ->
                SyncRepository.getInstance(appContext).clearLocalData(appContext));
        activity.startActivity(MainActivity.loginIntent(activity));
        activity.finish();
    }
}
