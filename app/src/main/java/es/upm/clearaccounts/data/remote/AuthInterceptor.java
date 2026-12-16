package es.upm.clearaccounts.data.remote;

import androidx.annotation.NonNull;

import java.io.IOException;

import es.upm.clearaccounts.session.SessionManager;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Intercepta todas las peticiones HTTP y añade el token JWT en la cabecera Authorization
 * cuando el usuario ha iniciado sesión. Si no hay token, la petición se envía sin cabecera.
 */
public class AuthInterceptor implements Interceptor {

    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        String token = SessionManager.getInstance().getToken();

        if (token != null && !token.isEmpty()) {
            request = request.newBuilder()
                    .header("Authorization", "Bearer " + token)
                    .build();
        }

        return chain.proceed(request);
    }
}
