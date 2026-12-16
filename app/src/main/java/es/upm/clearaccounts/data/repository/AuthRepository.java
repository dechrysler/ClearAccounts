package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.util.Log;

import java.io.IOException;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.MessageResponse;
import es.upm.clearaccounts.data.remote.dto.RegisterRequest;
import es.upm.clearaccounts.data.remote.dto.ResendCodeRequest;
import es.upm.clearaccounts.data.remote.dto.VerifyRequest;
import retrofit2.Response;
import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.remote.dto.LoginRequest;

/**
 * Gestiona las peticiones de autenticación fuera del hilo de la interfaz.
 * Las Activities reciben los resultados mediante callbacks en el hilo principal.
 */
public final class AuthRepository {

    private static final String TAG = "AuthRepository";
    private static AuthRepository instance;

    private final Context appContext;
    private final AppExecutors executors = AppExecutors.get();

    /**
     * Devuelve una instancia compartida con el contexto de la aplicación.
     * Así evitamos conservar una referencia a una Activity que pueda cerrarse.
     */
    public static synchronized AuthRepository getInstance(Context context) {
        if (instance == null) {
            instance = new AuthRepository(context.getApplicationContext());
        }

        return instance;
    }

    /** Conserva el contexto global para obtener los textos de error. */
    private AuthRepository(Context appContext) {
        this.appContext = appContext;
    }

    /**
     * Solicita al servidor el envío del código de registro.
     * La cuenta se creará posteriormente, al verificar ese código.
     *
     * @param name nombre validado
     * @param email correo validado
     * @param password contraseña original, sin recortar espacios
     * @param callback resultado que se entregará en el hilo principal
     */
    public void register(
            String name,
            String email,
            String password,
            RepositoryCallback<String> callback) {

        // execute() bloquea el hilo que lo llama: por eso va dentro del executor.
        executors.io().execute(() -> {
            try {
                RegisterRequest request =
                        new RegisterRequest(name, email, password);

                Response<MessageResponse> response =
                        RetrofitClient.API.register(request).execute();

                MessageResponse body = response.body();

                if (response.code() == 202
                        && body != null
                        && body.getMessage() != null) {

                    String message = body.getMessage();

                    // Volvemos al hilo principal antes de avisar a la Activity.
                    executors.main(() -> callback.onSuccess(message));

                } else {
                    // Conservamos el mensaje del servidor: correo ocupado, límites, etc.
                    String serverMessage = ApiErrors.message(response);

                    String message = serverMessage != null
                            ? serverMessage
                            : appContext.getString(R.string.auth_error_server);

                    executors.main(() -> callback.onError(message));
                }

            } catch (IOException e) {
                Log.e(TAG, "No se pudo solicitar el registro", e);

                String message =
                        appContext.getString(R.string.auth_error_connection);

                executors.main(() -> callback.onError(message));
            }
        });
    }
    /**
     * Comprueba las credenciales contra el backend en segundo plano.
     * Devuelve el token y el usuario cuando el servidor acepta el inicio de sesión.
     *
     * @param email correo introducido
     * @param password contraseña original
     * @param callback resultado entregado en el hilo principal
     */
    public void login(
            String email,
            String password,
            RepositoryCallback<AuthResponse> callback) {

        executors.io().execute(() -> {
            try {
                LoginRequest request = new LoginRequest(email, password);

                Response<AuthResponse> response =
                        RetrofitClient.API.login(request).execute();

                AuthResponse auth = response.body();

                // Comprobamos los datos necesarios antes de aceptar la sesión.
                if (response.isSuccessful()
                        && auth != null
                        && auth.getUser() != null
                        && auth.getUser().getId() > 0
                        && auth.getToken() != null
                        && !auth.getToken().trim().isEmpty()) {

                    executors.main(() -> callback.onSuccess(auth));

                } else {
                    String message;

                    if (response.code() == 401) {
                        message = appContext.getString(
                                R.string.login_bad_credentials);
                    } else {
                        String serverMessage = ApiErrors.message(response);

                        message = serverMessage != null
                                ? serverMessage
                                : appContext.getString(R.string.auth_error_server);
                    }

                    executors.main(() -> callback.onError(message));
                }

            } catch (IOException e) {
                Log.e(TAG, "No se pudo iniciar sesión", e);

                String message =
                        appContext.getString(R.string.auth_error_connection);

                executors.main(() -> callback.onError(message));
            }
        });
    }

    /**
     * Segundo paso del registro: envía el código de 6 dígitos que llegó al correo.
     * Si es correcto, el servidor crea la cuenta y devuelve el token (ya queda logado).
     *
     * @param password la MISMA contraseña del primer paso (el servidor la comprueba)
     */
    public void verifyRegistration(
            String email,
            String code,
            String password,
            RepositoryCallback<AuthResponse> callback) {

        executors.io().execute(() -> {
            try {
                Response<AuthResponse> response = RetrofitClient.API
                        .verifyRegistration(new VerifyRequest(email, code, password))
                        .execute();
                AuthResponse auth = response.body();

                if (response.isSuccessful()
                        && auth != null
                        && auth.getUser() != null
                        && auth.getToken() != null) {
                    executors.main(() -> callback.onSuccess(auth));
                } else {
                    // Código incorrecto o caducado: el servidor explica cuál en «message».
                    String serverMessage = ApiErrors.message(response);
                    String message = serverMessage != null
                            ? serverMessage
                            : appContext.getString(R.string.auth_error_server);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.e(TAG, "No se pudo verificar el código", e);
                String message = appContext.getString(R.string.auth_error_connection);
                executors.main(() -> callback.onError(message));
            }
        });
    }

    /** Pide al servidor un código nuevo para un registro pendiente. */
    public void resendCode(String email, RepositoryCallback<String> callback) {
        executors.io().execute(() -> {
            try {
                Response<MessageResponse> response = RetrofitClient.API
                        .resendVerificationCode(new ResendCodeRequest(email))
                        .execute();
                MessageResponse body = response.body();

                if (response.isSuccessful() && body != null && body.getMessage() != null) {
                    String message = body.getMessage();
                    executors.main(() -> callback.onSuccess(message));
                } else {
                    String serverMessage = ApiErrors.message(response);
                    String message = serverMessage != null
                            ? serverMessage
                            : appContext.getString(R.string.auth_error_server);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.e(TAG, "No se pudo reenviar el código", e);
                String message = appContext.getString(R.string.auth_error_connection);
                executors.main(() -> callback.onError(message));
            }
        });
    }
}