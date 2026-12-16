package es.upm.clearaccounts.session;

import androidx.annotation.Nullable;

/**
 * Mantiene el token JWT y el id del usuario autenticado en memoria.
 * TODO: En F02 se ampliará para guardar el token cifrado con Android Keystore cuando
 * el usuario marque mantener la sesión iniciada.
 */
public final class SessionManager {

    private static final SessionManager INSTANCE = new SessionManager();

    private volatile String token;
    private volatile long userId = -1L;

    private SessionManager() {
    }

    /** Devuelve la instancia única de SessionManager. */
    public static SessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * Guarda el token JWT y el id del usuario en memoria tras iniciar sesión.
     *
     * @param token token JWT devuelto por el servidor
     * @param userId identificador del usuario autenticado
     */
    public void setSession(String token, long userId) {
        this.token = token;
        this.userId = userId;
    }

    /** Devuelve el token JWT actual o null si no hay sesión iniciada. */
    @Nullable
    public String getToken() {
        return token;
    }

    /** Devuelve el id del usuario autenticado o -1 si no hay sesión. */
    public long getUserId() {
        return userId;
    }

    /** Indica si hay un token activo en memoria. */
    public boolean isLoggedIn() {
        return token != null && !token.isEmpty();
    }

    /** Borra el token y el usuario en memoria al cerrar sesión. */
    public void clear() {
        this.token = null;
        this.userId = -1L;
    }
}
