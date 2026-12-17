package es.upm.clearaccounts.data.remote;

import java.util.List;

import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.remote.dto.ExpenseRequest;
import es.upm.clearaccounts.data.remote.dto.CoOwnerRequest;
import es.upm.clearaccounts.data.remote.dto.GroupRequest;
import es.upm.clearaccounts.data.remote.dto.HealthResponse;
import es.upm.clearaccounts.data.remote.dto.ImageUploadResponse;
import es.upm.clearaccounts.data.remote.dto.JoinGroupRequest;
import es.upm.clearaccounts.data.remote.dto.LoginRequest;
import es.upm.clearaccounts.data.remote.dto.MessageResponse;
import es.upm.clearaccounts.data.remote.dto.RegisterRequest;
import es.upm.clearaccounts.data.remote.dto.ResendCodeRequest;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.data.remote.dto.SyncResponse;
import es.upm.clearaccounts.data.remote.dto.UpdateMeRequest;
import es.upm.clearaccounts.data.remote.dto.VerifyRequest;
import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * Listado de todos los endpoints de la API REST de ClearAccounts.
 * Todos los endpoints requieren el token JWT salvo los de registro y login.
 * 
 * Importante: no incluir la barra inicial en la ruta.
 */
public interface ApiService {

    /** Comprueba el estado del servidor */
    @GET("api/health")
    Call<HealthResponse> health();

    /** Inicia el registro enviando un código de 6 dígitos al correo. */
    @POST("api/auth/register")
    Call<MessageResponse> register(@Body RegisterRequest body);

    /** Confirma el codigo de verificación del registro y devuelve el token JWT y el usuario. */
    @POST("api/auth/register/verify")
    Call<AuthResponse> verifyRegistration(@Body VerifyRequest body);

    /** Reenvía un nuevo código de verificación. */
    @POST("api/auth/register/resend")
    Call<MessageResponse> resendVerificationCode(@Body ResendCodeRequest body);

    /** Inicia sesión con correo y contraseña y devuelve el token JWT y el usuario. */
    @POST("api/auth/login")
    Call<AuthResponse> login(@Body LoginRequest body);

    /** Notifica el cierre de sesión al servidor. */
    @POST("api/auth/logout")
    Call<Void> logout();

    /** Devuelve los datos del usuario autenticado. */
    @GET("api/me")
    Call<User> getMe();

    /** Actualiza el nombre y la foto de perfil del usuario autenticado. */
    @PUT("api/me")
    Call<User> updateMe(@Body UpdateMeRequest body);

    /** Devuelve la lista fija de categorías del servidor. */
    @GET("api/categories")
    Call<List<Category>> getCategories();

    /** Sube una imagen (JPEG o PNG) y devuelve su ruta relativa en el servidor. */
    @Multipart
    @POST("api/images")
    Call<ImageUploadResponse> uploadImage(@Part MultipartBody.Part file);

    /** Crea un gasto, ya sea personal o compartido. */
    @POST("api/expenses")
    Call<Expense> createExpense(@Body ExpenseRequest body);

    /** Edita un gasto (solo puede hacerlo el creador de ese gasto). */
    @PUT("api/expenses/{id}")
    Call<Expense> updateExpense(@Path("id") long id, @Body ExpenseRequest body);

    /** Borra un gasto existente (solo puede hacerlo el creador). */
    @DELETE("api/expenses/{id}")
    Call<Void> deleteExpense(@Path("id") long id);

    /** Crea un nuevo grupo, con el creador como miembro. */
    @POST("api/groups")
    Call<Group> createGroup(@Body GroupRequest body);

    /** Edita un grupo existente (solo puede hacerlo el creador). */
    @PUT("api/groups/{id}")
    Call<Group> updateGroup(@Path("id") long id, @Body GroupRequest body);

    /** Nombra, cambia o quita (userId = null) al copropietario del grupo (solo el creador). */
    @PUT("api/groups/{id}/co-owner")
    Call<Group> setCoOwner(@Path("id") long id, @Body CoOwnerRequest body);

    /** Une al usuario autenticado a un grupo mediante su código de 6 dígitos. */
    @POST("api/groups/join")
    Call<Group> joinGroup(@Body JoinGroupRequest body);

    /** Registra una liquidación entre dos miembros de un grupo. */
    @POST("api/groups/{id}/settlements")
    Call<Settlement> createSettlement(@Path("id") long groupId, @Body SettlementRequest body);

    /** Borra un gasto existente (solo puede hacerlo el creador). */
    @DELETE("api/settlements/{id}")
    Call<Void> deleteSettlement(@Path("id") long id);

    /** Descarga los cambios visibles para el usuario desde el instante since (ms UTC). */
    @GET("api/sync")
    Call<SyncResponse> sync(@Query("since") long since);
}
