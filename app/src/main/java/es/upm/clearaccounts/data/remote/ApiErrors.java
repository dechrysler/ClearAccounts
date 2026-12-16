package es.upm.clearaccounts.data.remote;

import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import okhttp3.ResponseBody;
import retrofit2.Response;

/**
 * Extrae el código y el mensaje de error del cuerpo JSON devuelto por el backend
 * cuando una petición HTTP falla (4xx o 5xx).
 */
public final class ApiErrors {

    private static final Gson GSON = new Gson();

    private ApiErrors() {
    }

    /**
     * Devuelve el campo message del JSON de error del servidor o null si no se puede leer.
     *
     * @param response respuesta fallida de Retrofit
     * @return mensaje legible en español o null
     */
    @Nullable
    public static String message(Response<?> response) {
        ErrorBody parsed = parse(response);
        return parsed != null ? parsed.message : null;
    }

    /**
     * Devuelve el campo error (código corto como EMAIL_TAKEN o SPLIT_MISMATCH) o null.
     *
     * @param response respuesta fallida de Retrofit
     * @return código de error del servidor o null
     */
    @Nullable
    public static String errorCode(Response<?> response) {
        ErrorBody parsed = parse(response);
        return parsed != null ? parsed.error : null;
    }

    /**
     * Lee el cuerpo de error de una respuesta Retrofit en un solo paso.
     *
     * @param response respuesta fallida de Retrofit
     * @return objeto con error y message o null si el cuerpo no es JSON válido
     */
    @Nullable
    public static ErrorBody parse(Response<?> response) {
        if (response == null) {
            return null;
        }
        try (ResponseBody body = response.errorBody()) {
            if (body == null) {
                return null;
            }
            return GSON.fromJson(body.charStream(), ErrorBody.class);
        } catch (RuntimeException e) {
            // El cuerpo no tenía el formato JSON esperado.
            return null;
        }
    }

    /** Representa el formato estándar de error del backend: {"error": "...", "message": "..."}. */
    public static final class ErrorBody {

        @SerializedName("error")
        public final String error;

        @SerializedName("message")
        public final String message;

        public ErrorBody(@Nullable String error, @Nullable String message) {
            this.error = error;
            this.message = message;
        }
    }
}
