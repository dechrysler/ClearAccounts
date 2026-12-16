package es.upm.clearaccounts.session;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Sesión del usuario autenticado (token JWT e id de usuario).
 *
 * El token siempre vive en memoria mientras la app está abierta. Si en el login se marca
 * «Mantener sesión iniciada», además se guarda CIFRADO (ver {@link TokenCipher}) en
 * SharedPreferences, así al volver a abrir la app se entra directamente, incluso sin
 * conexión (requisito «Login con check para mantener al usuario logado»).
 */
public final class SessionManager {

    private static final String TAG = "SessionManager";
    private static final String PREFS_NAME = "session_prefs";
    private static final String KEY_TOKEN = "encrypted_token";
    private static final String KEY_USER_ID = "user_id";

    private static final SessionManager INSTANCE = new SessionManager();

    /** Se rellena en {@link #init(Context)}; null solo en tests sin contexto de Android. */
    @Nullable
    private SharedPreferences prefs;
    private volatile String token;
    private volatile long userId = -1L;

    private SessionManager() {
    }

    /** Devuelve la instancia única de SessionManager. */
    public static SessionManager getInstance() {
        return INSTANCE;
    }

    /**
     * Conecta el SessionManager con las SharedPreferences. Se llama una vez desde
     * {@code ClearAccountsApp.onCreate()}, antes de que se abra cualquier pantalla.
     */
    public synchronized void init(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Inicia la sesión tras el login o el registro.
     *
     * @param remember true si el usuario marcó «Mantener sesión iniciada»: el token se
     *                 guarda cifrado para la próxima vez. Si es false, solo vive en memoria.
     */
    public synchronized void startSession(String token, long userId, boolean remember) {
        this.token = token;
        this.userId = userId;
        if (prefs == null) {
            return;
        }
        if (!remember) {
            prefs.edit().clear().apply();
            return;
        }
        try {
            // apply() guarda en segundo plano; commit() bloquearía el hilo (sesión 8a).
            prefs.edit()
                    .putString(KEY_TOKEN, TokenCipher.encrypt(token))
                    .putLong(KEY_USER_ID, userId)
                    .apply();
        } catch (GeneralSecurityException | IOException e) {
            // Si el cifrado falla, la sesión sigue en memoria: solo se pierde el «recordar».
            Log.e(TAG, "No se pudo guardar la sesión cifrada", e);
        }
    }

    /** Guarda la sesión solo en memoria (la usan los tests de integración). */
    public void setSession(String token, long userId) {
        startSession(token, userId, false);
    }

    /**
     * Devuelve el token actual o null. Si la app se acaba de abrir y hay una sesión
     * guardada, la descifra aquí la primera vez.
     */
    @Nullable
    public synchronized String getToken() {
        if (token == null && prefs != null && prefs.contains(KEY_TOKEN)) {
            try {
                token = TokenCipher.decrypt(prefs.getString(KEY_TOKEN, ""));
                userId = prefs.getLong(KEY_USER_ID, -1L);
            } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
                // Por ejemplo, la app se restauró en otro móvil sin la clave del Keystore.
                Log.e(TAG, "La sesión guardada no se puede leer: se borra", e);
                prefs.edit().clear().apply();
            }
        }
        return token;
    }

    /** Devuelve el id del usuario autenticado o -1 si no hay sesión. */
    public synchronized long getUserId() {
        getToken();
        return userId;
    }

    /** Indica si hay sesión (en memoria o guardada). */
    public boolean isLoggedIn() {
        String current = getToken();
        return current != null && !current.isEmpty();
    }

    /** Borra la sesión de memoria y del almacenamiento. */
    public synchronized void clear() {
        token = null;
        userId = -1L;
        if (prefs != null) {
            prefs.edit().clear().apply();
        }
    }
}
