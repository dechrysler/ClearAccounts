package es.upm.clearaccounts.data.local;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import es.upm.clearaccounts.data.repository.SyncRepository;

/**
 * Gestiona la creación y actualización de la base de datos local clearaccounts.db.
 * Hay una unica instancia en toda la app.
 */
public class ClearAccountsDbHelper extends SQLiteOpenHelper {

    public static final String DATABASE_NAME = "clearaccounts.db";
    /** Versión 2: la tabla de grupos gana la columna co_owner_id (F29). */
    public static final int DATABASE_VERSION = 2;

    private static ClearAccountsDbHelper instance;

    /** Contexto de aplicación: lo necesita onUpgrade para reiniciar el «since» de la sincronización. */
    private final Context appContext;

    /**
     * Devuelve la instancia unica del helper usando el contexto de aplicación.
     *
     * @param context cualquier contexto de Android
     * @return instancia compartida de ClearAccountsDbHelper
     */
    public static synchronized ClearAccountsDbHelper getInstance(Context context) {
        if (instance == null) {
            instance = new ClearAccountsDbHelper(context.getApplicationContext());
        }
        return instance;
    }

    private ClearAccountsDbHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        this.appContext = context;
    }

    /**
     * Crea todas las tablas locales la primera vez que se abre la base de datos.
     */
    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(ClearAccountsContract.UserEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.CategoryEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.GroupEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.GroupMemberEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.ExpenseEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.ExpenseSplitEntry.SQL_CREATE);
        db.execSQL(ClearAccountsContract.SettlementEntry.SQL_CREATE);
    }

    /**
     * Recrea todas las tablas cuando la version de la BD cambia.
     * Se pierden los datos locales, pero a la proxima sincronizacion
     * se vuelve a descargar.
     *
     * Además se reinicia el «since» de la sincronización (SharedPreferences): si no, la
     * siguiente sincronización pediría solo los cambios recientes y las tablas recién
     * recreadas se quedarían vacías. Con since = 0 el servidor devuelve todo.
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.SettlementEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.ExpenseSplitEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.ExpenseEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.GroupMemberEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.GroupEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.CategoryEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.UserEntry.TABLE_NAME);
        onCreate(db);
        SyncRepository.resetSince(appContext);
    }
}
