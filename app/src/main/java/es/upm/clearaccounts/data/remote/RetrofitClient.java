package es.upm.clearaccounts.data.remote;

import java.util.concurrent.TimeUnit;

import es.upm.clearaccounts.BuildConfig;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Cliente de Retrofit para acceder a la API.
 * Punto de acceso a la API. Los clientes de 
 * OkHttpClient y Retrofit se crean una vez y se reutilizan en la app.
 */
public final class RetrofitClient {

    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .addInterceptor(new AuthInterceptor())
            .build();

    private static final Retrofit RETROFIT = new Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(HTTP_CLIENT)
            .addConverterFactory(GsonConverterFactory.create())
            .build();

    /** Instancia compartida con todos los endpoints de la API. */
    public static final ApiService API = RETROFIT.create(ApiService.class);

    private RetrofitClient() {
    }
}
