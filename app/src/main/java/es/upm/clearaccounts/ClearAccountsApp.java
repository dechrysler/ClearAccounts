package es.upm.clearaccounts;

import android.app.Application;

import es.upm.clearaccounts.session.SessionManager;

/**
 * Punto de entrada global de la aplicacion.
 * una unica instancia que estara viva todo el tiempo que
 * la aplicacion este en memoria.
 */
public class ClearAccountsApp extends Application {

    private static ClearAccountsApp instance;

    /**
     * Al crearse, guardamos la instancia de la app y preparamos la sesión guardada
     * (si el usuario marcó «Mantener sesión iniciada», se podrá entrar sin login).
     */
    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        SessionManager.getInstance().init(this);
    }

    /**
     * Devuelve la unica instancia de la aplicación.
     *
     * @return instancia de ClearAccountsApp
     */
    public static ClearAccountsApp getInstance() {
        return instance;
    }
}
