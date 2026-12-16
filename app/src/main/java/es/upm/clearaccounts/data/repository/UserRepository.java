package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.IOException;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.UpdateMeRequest;
import es.upm.clearaccounts.session.SessionManager;
import retrofit2.Response;

/** Datos del usuario actual para la pantalla de Perfil (F17). */
public final class UserRepository {

    private static final String TAG = "UserRepository";
    private static UserRepository instance;

    private final Context appContext;
    private final UserDao userDao;
    private final AppExecutors executors = AppExecutors.get();

    public static synchronized UserRepository getInstance(Context context) {
        if (instance == null) {
            instance = new UserRepository(context.getApplicationContext());
        }
        return instance;
    }

    private UserRepository(Context appContext) {
        this.appContext = appContext;
        userDao = new SQLiteUserDao(ClearAccountsDbHelper.getInstance(appContext));
    }

    /** Mi usuario desde SQLite (null si aún no se ha sincronizado nunca). */
    public void getMe(RepositoryCallback<User> callback) {
        executors.io().execute(() -> {
            User me = userDao.getById(SessionManager.getInstance().getUserId());
            executors.main(() -> callback.onSuccess(me));
        });
    }

    /** Cambia mi nombre y/o mi foto en el servidor (PUT /api/me) y lo guarda en SQLite. */
    public void updateMe(String name, @Nullable String avatarUrl, RepositoryCallback<User> callback) {
        executors.io().execute(() -> {
            try {
                Response<User> response =
                        RetrofitClient.API.updateMe(new UpdateMeRequest(name, avatarUrl)).execute();
                User updated = response.body();
                if (response.isSuccessful() && updated != null) {
                    userDao.upsert(updated);
                    executors.main(() -> callback.onSuccess(updated));
                } else {
                    String serverMessage = ApiErrors.message(response);
                    String message = serverMessage != null ? serverMessage
                            : appContext.getString(R.string.auth_error_server);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión al actualizar el perfil", e);
                String message = appContext.getString(R.string.needs_connection);
                executors.main(() -> callback.onError(message));
            }
        });
    }
}
