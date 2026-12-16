# Red con Retrofit + Gson

Sesión 7b del curso. Endpoints y JSON: `docs/modelo-datos-y-api.md`.

## Dependencias (aprobadas)

`gradle/libs.versions.toml`:

```toml
[versions]
retrofit = "3.0.0"

[libraries]
retrofit = { group = "com.squareup.retrofit2", name = "retrofit", version.ref = "retrofit" }
retrofit-converter-gson = { group = "com.squareup.retrofit2", name = "converter-gson", version.ref = "retrofit" }
```

`app/build.gradle.kts`: `implementation(libs.retrofit)` e `implementation(libs.retrofit.converter.gson)`.

## URL del servidor desde `local.properties`

```kotlin
// app/build.gradle.kts (es configuración de Gradle, no código de la app)
import java.util.Properties

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val apiBaseUrl: String = localProps.getProperty("clearaccounts.apiBaseUrl", "http://10.0.2.2:8080/")

android {
    buildFeatures { buildConfig = true }
    defaultConfig {
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }
}
```

> **Estado (17/12/2026):** el backend solo corre en local con Docker (el despliegue B08 está pendiente). El valor por defecto `http://10.0.2.2:8080/` es el del emulador. Para un **móvil real por USB**, pon `clearaccounts.apiBaseUrl=http://localhost:8080/` en `local.properties` y ejecuta `adb reverse tcp:8080 tcp:8080`. El HTTP sin cifrar solo se permite para `10.0.2.2` y `localhost` en `res/xml/network_security_config.xml`.

## RetrofitClient (se crea una sola vez)

```java
package es.upm.clearaccounts.data.remote;

import java.util.concurrent.TimeUnit;

import es.upm.clearaccounts.BuildConfig;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Punto único de acceso a la API del backend.
 * Retrofit se crea UNA vez (miembros static final): crearlo en cada clic es un error típico (sesión 7b).
 */
public final class RetrofitClient {

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)   // mismos tiempos que en las sesiones del curso
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(new AuthInterceptor()) // añade "Authorization: Bearer <token>"
            .build();

    private static final Retrofit RETROFIT = new Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)      // tiene que acabar en "/"
            .client(HTTP_CLIENT)
            .addConverterFactory(GsonConverterFactory.create())
            .build();

    /** Servicio con todos los endpoints del contrato. */
    public static final ApiService API = RETROFIT.create(ApiService.class);

    private RetrofitClient() { }
}
```

## AuthInterceptor

```java
import androidx.annotation.NonNull;
import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response; // ojo: es el Response de OkHttp, no el de Retrofit

/** Añade el token de sesión a cada petición. OkHttp lo llama en el hilo de la petición. */
public class AuthInterceptor implements Interceptor {
    @NonNull
    @Override
    public Response intercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        String token = SessionManager.getInstance().getToken(); // null si no hay sesión
        if (token != null) {
            request = request.newBuilder()
                    .header("Authorization", "Bearer " + token)
                    .build();
        }
        return chain.proceed(request);
    }
}
```

## ApiService

```java
/** Endpoints del backend. Las rutas van SIN "/" inicial: se añaden a BuildConfig.API_BASE_URL. */
public interface ApiService {

    @GET("api/health")
    Call<HealthResponse> health();

    @POST("api/auth/login")
    Call<AuthResponse> login(@Body LoginRequest body);

    @GET("api/sync")
    Call<SyncResponse> sync(@Query("since") long since);

    @POST("api/expenses")
    Call<Expense> createExpense(@Body ExpenseRequest body);

    @PUT("api/expenses/{id}")
    Call<Expense> updateExpense(@Path("id") long id, @Body ExpenseRequest body);

    @DELETE("api/expenses/{id}")
    Call<Void> deleteExpense(@Path("id") long id);

    @Multipart
    @POST("api/images")
    Call<ImageUploadResponse> uploadImage(@Part MultipartBody.Part file);

    // … el resto de endpoints del contrato
}
```

## DTO con Gson

```java
/** Respuesta de login y registro: {"token": "...", "user": {...}}. */
public class AuthResponse {
    // El nombre tiene que coincidir con el JSON real: si no, Gson deja null sin avisar.
    @SerializedName("token") private String token;
    @SerializedName("user") private User user;

    public String getToken() { return token; }
    public User getUser() { return user; }
}
```

## Llamada desde un repositorio (siempre en segundo plano)

```java
// Dentro del executor de AppExecutors, NUNCA en el hilo principal: execute() es síncrono.
try {
    Response<AuthResponse> response = RetrofitClient.API.login(new LoginRequest(email, password)).execute();
    if (response.isSuccessful() && response.body() != null) {
        AuthResponse auth = response.body();
        // … guardar sesión, devolver el usuario por el callback
    } else if (response.code() == 401) {
        // credenciales incorrectas o sesión caducada
    } else {
        String message = ApiErrors.message(response); // lee {"error": "...", "message": "..."}
    }
} catch (IOException e) {
    // sin conexión o servidor caído → R.string.error_no_connection
}
```

## Leer los errores del backend

```java
public final class ApiErrors {
    private static final Gson GSON = new Gson();

    private ApiErrors() { }

    /** Devuelve el "message" del JSON de error del backend, o null si no se puede leer. */
    @Nullable
    public static String message(retrofit2.Response<?> response) {
        try (ResponseBody body = response.errorBody()) {
            if (body == null) return null;
            ApiError error = GSON.fromJson(body.charStream(), ApiError.class);
            return error != null ? error.message : null;
        } catch (RuntimeException e) {
            return null; // el cuerpo no era el JSON esperado
        }
    }

    static class ApiError {
        String error;
        String message;
    }
}
```

## Subir una imagen (multipart)

La subida real está en `data/repository/ImageRepository` (reduce la foto a 1280 px en JPEG al 80 % y llama a `POST /api/images` en el executor de E/S; ver paquete `data/repository`):

```java
ImageRepository.getInstance(context).upload(uri, new RepositoryCallback<String>() {
    @Override
    public void onSuccess(String url) {
        // url = "images/<uuid>.jpg": es lo que se guarda en receiptUrl, imageUrl o avatarUrl
    }

    @Override
    public void onError(String message) {
        // mostrar el error (ya viene en español o de strings.xml)
    }
});
```

Detalles de compresión, cámara y galería en [imagenes.md](imagenes.md). Si alguna vez se llama a la API directamente desde la UI, se usa `enqueue(new Callback<…>() { … })` (sus métodos ya llegan al hilo principal), desactivando el botón mientras dura la petición. Pero el patrón del proyecto es **repositorio + executor**.
