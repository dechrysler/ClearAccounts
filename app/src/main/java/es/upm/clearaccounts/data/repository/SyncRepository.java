package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.local.dao.CategoryDao;
import es.upm.clearaccounts.data.local.dao.ExpenseDao;
import es.upm.clearaccounts.data.local.dao.GroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteCategoryDao;
import es.upm.clearaccounts.data.local.dao.SQLiteExpenseDao;
import es.upm.clearaccounts.data.local.dao.SQLiteGroupDao;
import es.upm.clearaccounts.data.local.dao.SQLiteSettlementDao;
import es.upm.clearaccounts.data.local.dao.SQLiteUserDao;
import es.upm.clearaccounts.data.local.dao.SettlementDao;
import es.upm.clearaccounts.data.local.dao.UserDao;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupMember;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.SyncResponse;
import es.upm.clearaccounts.notifications.ChangeNotifier;
import es.upm.clearaccounts.session.SessionManager;
import retrofit2.Response;

/**
 * Sincroniza la base de datos local (SQLite) con el servidor.
 *
 * Idea clave del modo sin conexión: la interfaz SIEMPRE lee de SQLite. Este repositorio es
 * el único que descarga datos del servidor ({@code GET /api/sync?since=}) y los copia a
 * SQLite. Si no hay red, la sincronización falla pero la app sigue mostrando lo que tenía.
 *
 * Es incremental: el servidor solo devuelve lo que ha cambiado desde la última vez
 * ({@code since}); la primera vez (since = 0) lo devuelve todo.
 */
public final class SyncRepository {

    private static final String TAG = "SyncRepository";
    /** Nombre del fichero de SharedPreferences donde se guarda el «since» (público: lo usa el DbHelper). */
    public static final String PREFS_NAME = "sync_prefs";
    /** Clave del «since»: hora del servidor (ms) de la última sincronización correcta. */
    public static final String KEY_LAST_SERVER_TIME = "last_server_time";
    private static final String KEY_LAST_SYNC_AT = "last_sync_at";

    private static SyncRepository instance;

    private final Context appContext;
    private final ClearAccountsDbHelper dbHelper;
    private final SharedPreferences prefs;
    private final ImageLoader imageLoader;
    private final UserDao userDao;
    private final CategoryDao categoryDao;
    private final GroupDao groupDao;
    private final ExpenseDao expenseDao;
    private final SettlementDao settlementDao;
    private final AppExecutors executors = AppExecutors.get();

    /** Evita que dos sincronizaciones (p. ej. la del JobService y la manual) se pisen. */
    private final Object syncLock = new Object();

    public static synchronized SyncRepository getInstance(Context context) {
        if (instance == null) {
            instance = new SyncRepository(context.getApplicationContext());
        }
        return instance;
    }

    private SyncRepository(Context appContext) {
        this.appContext = appContext;
        dbHelper = ClearAccountsDbHelper.getInstance(appContext);
        prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        imageLoader = ImageLoader.get(appContext);
        userDao = new SQLiteUserDao(dbHelper);
        categoryDao = new SQLiteCategoryDao(dbHelper);
        groupDao = new SQLiteGroupDao(dbHelper);
        expenseDao = new SQLiteExpenseDao(dbHelper);
        settlementDao = new SQLiteSettlementDao(dbHelper);
    }

    /**
     * Sincroniza en segundo plano y entrega el resultado en el hilo principal.
     * Lo usan las pantallas (deslizar hacia abajo, «Sincronizar ahora», abrir la app).
     */
    public void sync(RepositoryCallback<SyncResult> callback) {
        executors.io().execute(() -> {
            SyncResult result = syncBlocking();
            executors.main(() -> callback.onSuccess(result));
        });
    }

    /**
     * Sincroniza en el hilo actual (bloqueante). La usa el {@code SyncJobService}, que ya
     * corre en un hilo propio, y {@link #sync(RepositoryCallback)}.
     */
    public SyncResult syncBlocking() {
        synchronized (syncLock) {
            long myUserId = SessionManager.getInstance().getUserId();
            if (myUserId <= 0) {
                return SyncResult.of(SyncResult.Status.UNAUTHORIZED);
            }
            long since = prefs.getLong(KEY_LAST_SERVER_TIME, 0L);

            Response<SyncResponse> response;
            try {
                response = RetrofitClient.API.sync(since).execute();
            } catch (IOException e) {
                Log.w(TAG, "Sin conexión con el servidor", e);
                return SyncResult.of(SyncResult.Status.NO_CONNECTION);
            }
            if (response.code() == 401) {
                return SyncResult.of(SyncResult.Status.UNAUTHORIZED);
            }
            SyncResponse body = response.body();
            if (!response.isSuccessful() || body == null) {
                Log.e(TAG, "Error del servidor al sincronizar: " + response.code());
                return SyncResult.of(SyncResult.Status.ERROR);
            }

            // La primera sincronización (since = 0) no genera notificaciones: sería avisar
            // de todo el historial de golpe.
            boolean notify = since > 0;
            List<Expense> newShared = new ArrayList<>();
            List<Settlement> newSettlements = new ArrayList<>();

            saveInTransaction(body, myUserId, notify, newShared, newSettlements);

            // Solo después de guardar todo correctamente avanzamos el «since».
            prefs.edit()
                    .putLong(KEY_LAST_SERVER_TIME, body.getServerTime())
                    .putLong(KEY_LAST_SYNC_AT, System.currentTimeMillis())
                    .apply();

            prefetchImages(body);
            SyncResult result = new SyncResult(SyncResult.Status.OK, newShared, newSettlements);
            // Lo nuevo de otras personas se avisa con notificaciones (da igual quién sincronice:
            // el JobService, la apertura de la app o «Sincronizar ahora»).
            ChangeNotifier.notify(appContext, result);
            return result;
        }
    }

    /**
     * Guarda la respuesta en SQLite dentro de UNA transacción: o se guarda todo o nada,
     * así la base de datos nunca queda a medias si algo falla.
     */
    private void saveInTransaction(SyncResponse body, long myUserId, boolean notify,
            List<Expense> newShared, List<Settlement> newSettlements) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (User user : body.getUsers()) {
                userDao.upsert(user);
            }
            for (Category category : body.getCategories()) {
                categoryDao.upsert(category);
            }
            for (Group group : body.getGroups()) {
                if (group.isDeleted()) {
                    groupDao.delete(group.getId());
                } else {
                    groupDao.upsert(group);
                }
            }
            for (GroupMember member : body.getMembers()) {
                groupDao.upsertMember(member);
            }
            for (Expense expense : body.getExpenses()) {
                if (expense.isDeleted()) {
                    expenseDao.delete(expense.getId());
                    continue;
                }
                boolean isNew = expenseDao.getById(expense.getId()) == null;
                expenseDao.upsert(expense);
                if (notify && isNew && isSharedWithMeByOther(expense, myUserId)) {
                    newShared.add(expense);
                }
            }
            for (Settlement settlement : body.getSettlements()) {
                if (settlement.isDeleted()) {
                    settlementDao.delete(settlement.getId());
                    continue;
                }
                boolean isNew = settlementDao.getById(settlement.getId()) == null;
                settlementDao.upsert(settlement);
                if (notify && isNew && settlement.getCreatedBy() != myUserId
                        && (settlement.getFromUserId() == myUserId
                        || settlement.getToUserId() == myUserId)) {
                    newSettlements.add(settlement);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Gasto de grupo creado por otra persona en el que tengo una parte. */
    private static boolean isSharedWithMeByOther(Expense expense, long myUserId) {
        if (!expense.isShared() || expense.getCreatedBy() == myUserId
                || expense.getSplits() == null) {
            return false;
        }
        for (ExpenseSplit split : expense.getSplits()) {
            if (split.getUserId() == myUserId) {
                return true;
            }
        }
        return false;
    }

    /** Descarga a disco las imágenes nuevas para que se vean sin conexión. */
    private void prefetchImages(SyncResponse body) {
        for (Category category : body.getCategories()) {
            imageLoader.prefetch(category.getIconUrl());
        }
        for (Group group : body.getGroups()) {
            imageLoader.prefetch(group.getImageUrl());
        }
        for (Expense expense : body.getExpenses()) {
            imageLoader.prefetch(expense.getReceiptUrl());
        }
        for (User user : body.getUsers()) {
            imageLoader.prefetch(user.getAvatarUrl());
        }
    }

    /**
     * Olvida el «since» guardado, de modo que la próxima sincronización sea completa
     * ({@code since = 0}). Lo llama el {@link ClearAccountsDbHelper} al migrar la base de
     * datos: las tablas se recrean vacías y, si el «since» se conservara, el servidor solo
     * devolvería lo cambiado desde la última vez y los datos antiguos no volverían al móvil.
     *
     * Es estático porque el helper puede abrirse antes de que exista el repositorio.
     * Android comparte el mismo objeto SharedPreferences para un mismo nombre, así que la
     * instancia de este repositorio ve el cambio.
     */
    public static void resetSince(Context context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_SERVER_TIME)
                .apply();
    }

    /** Hora (ms) de la última sincronización correcta, o 0 si nunca se ha sincronizado. */
    public long getLastSyncAt() {
        return prefs.getLong(KEY_LAST_SYNC_AT, 0L);
    }

    /**
     * Borra todos los datos locales (al cerrar sesión): la base de datos, las imágenes y
     * el «since», para que el siguiente usuario empiece con una sincronización completa.
     */
    public void clearLocalData(Context context) {
        synchronized (syncLock) {
            prefs.edit().clear().apply();
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            // Recreamos las tablas con el propio DbHelper (mismo efecto que reinstalar).
            dbHelper.onUpgrade(db, ClearAccountsDbHelper.DATABASE_VERSION,
                    ClearAccountsDbHelper.DATABASE_VERSION);
            imageLoader.clearAll();
        }
    }
}
