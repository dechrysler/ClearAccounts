# SQLite: Contract, DbHelper y DAO

Sesión 8b. Estructura: **Modelo → Contract → DbHelper → DAO (interfaz) → SQLite…Dao (implementación) → Repositorio**. «No se permite escribir instrucciones SQL directamente desde MainActivity»: el SQL solo vive en los DAOs. Tablas y columnas: `docs/modelo-datos-y-api.md` §2 y §4.

## Contract

```java
/** Nombres de tablas y columnas de la base de datos local. No se instancia. */
public final class ClearAccountsContract {

    private ClearAccountsContract() { }

    /** Gastos (copia de la tabla del servidor). _ID guarda el id del servidor. */
    public static class ExpenseEntry implements BaseColumns {
        public static final String TABLE_NAME = "expenses";
        public static final String COLUMN_GROUP_ID = "group_id";
        public static final String COLUMN_CREATED_BY = "created_by";
        public static final String COLUMN_PAYER_ID = "payer_id";
        public static final String COLUMN_CATEGORY_ID = "category_id";
        public static final String COLUMN_CONCEPT = "concept";
        public static final String COLUMN_DESCRIPTION = "description";
        public static final String COLUMN_AMOUNT_CENTS = "amount_cents";
        public static final String COLUMN_DATE = "expense_date";
        public static final String COLUMN_PAYMENT_METHOD = "payment_method";
        public static final String COLUMN_RECEIPT_URL = "receipt_url";
        public static final String COLUMN_SPLIT_TYPE = "split_type";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + _ID + " INTEGER PRIMARY KEY, "               // id del servidor, sin AUTOINCREMENT
                + COLUMN_GROUP_ID + " INTEGER, "                // NULL = gasto personal
                + COLUMN_CREATED_BY + " INTEGER NOT NULL, "
                + COLUMN_PAYER_ID + " INTEGER NOT NULL, "
                + COLUMN_CATEGORY_ID + " INTEGER NOT NULL, "
                + COLUMN_CONCEPT + " TEXT NOT NULL, "
                + COLUMN_DESCRIPTION + " TEXT, "
                + COLUMN_AMOUNT_CENTS + " INTEGER NOT NULL, "   // céntimos
                + COLUMN_DATE + " TEXT NOT NULL, "              // yyyy-MM-dd
                + COLUMN_PAYMENT_METHOD + " TEXT NOT NULL, "
                + COLUMN_RECEIPT_URL + " TEXT, "
                + COLUMN_SPLIT_TYPE + " TEXT, "
                + COLUMN_CREATED_AT + " INTEGER NOT NULL, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL)";
    }

    /** Partes de un gasto compartido. Sin _ID: la clave es (expense_id, user_id). */
    public static class ExpenseSplitEntry {
        public static final String TABLE_NAME = "expense_splits";
        public static final String COLUMN_EXPENSE_ID = "expense_id";
        public static final String COLUMN_USER_ID = "user_id";
        public static final String COLUMN_AMOUNT_CENTS = "amount_cents";
        public static final String COLUMN_PERCENT_BP = "percent_bp";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + COLUMN_EXPENSE_ID + " INTEGER NOT NULL, "
                + COLUMN_USER_ID + " INTEGER NOT NULL, "
                + COLUMN_AMOUNT_CENTS + " INTEGER NOT NULL, "
                + COLUMN_PERCENT_BP + " INTEGER, "
                + "UNIQUE (" + COLUMN_EXPENSE_ID + ", " + COLUMN_USER_ID + ") ON CONFLICT REPLACE)";
    }

    // … una Entry por tabla: UserEntry, CategoryEntry, GroupEntry, GroupMemberEntry y SettlementEntry
}
```

## DbHelper

```java
public class ClearAccountsDbHelper extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "clearaccounts.db";
    public static final int DATABASE_VERSION = 1;

    private static ClearAccountsDbHelper instance;

    /** Una sola instancia para toda la app, con el contexto de la aplicación. */
    public static synchronized ClearAccountsDbHelper getInstance(Context context) {
        if (instance == null) instance = new ClearAccountsDbHelper(context.getApplicationContext());
        return instance;
    }

    private ClearAccountsDbHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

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
     * SQLite es solo una CACHÉ del servidor: al cambiar de versión se borra todo y se vuelve a crear.
     * No se pierde nada porque la siguiente sincronización completa (since = 0) lo descarga otra vez.
     * (En la sesión 8b se usa ALTER TABLE porque allí los datos solo existen en el móvil.)
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.SettlementEntry.TABLE_NAME);
        db.execSQL("DROP TABLE IF EXISTS " + ClearAccountsContract.ExpenseSplitEntry.TABLE_NAME);
        // … el resto de tablas …
        onCreate(db);
        // Después, SyncRepository tiene que hacer una sincronización completa (lastServerTime = 0).
    }
}
```

## DAO: interfaz e implementación

```java
public interface ExpenseDao {
    /** Inserta o reemplaza (lo que llega del servidor), con sus partes. */
    void upsert(Expense expense);

    /** Borra un gasto y sus partes (cuando llega con deleted: true). */
    void delete(long id);

    @Nullable
    Expense getById(long id);

    /** Mis gastos personales y los compartidos en los que tengo parte, de un mes. */
    List<Expense> getOfMonth(long myUserId, int year, int month);
}
```

```java
public class SQLiteExpenseDao implements ExpenseDao {
    private final ClearAccountsDbHelper dbHelper;

    public SQLiteExpenseDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(Expense e) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction(); // o se guarda todo (gasto + partes) o nada
        try {
            ContentValues values = new ContentValues();
            values.put(ExpenseEntry._ID, e.getId());
            if (e.getGroupId() != null) values.put(ExpenseEntry.COLUMN_GROUP_ID, e.getGroupId());
            else values.putNull(ExpenseEntry.COLUMN_GROUP_ID);
            values.put(ExpenseEntry.COLUMN_CONCEPT, e.getConcept());
            values.put(ExpenseEntry.COLUMN_AMOUNT_CENTS, e.getAmountCents());
            // … resto de columnas …
            db.insertWithOnConflict(ExpenseEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);

            // Las partes se sustituyen enteras
            db.delete(ExpenseSplitEntry.TABLE_NAME, ExpenseSplitEntry.COLUMN_EXPENSE_ID + " = ?",
                    new String[]{String.valueOf(e.getId())});
            if (e.getSplits() != null) {
                for (ExpenseSplit split : e.getSplits()) {
                    ContentValues sv = new ContentValues();
                    sv.put(ExpenseSplitEntry.COLUMN_EXPENSE_ID, e.getId());
                    sv.put(ExpenseSplitEntry.COLUMN_USER_ID, split.getUserId());
                    sv.put(ExpenseSplitEntry.COLUMN_AMOUNT_CENTS, split.getAmountCents());
                    if (split.getPercentBp() != null) sv.put(ExpenseSplitEntry.COLUMN_PERCENT_BP, split.getPercentBp());
                    db.insert(ExpenseSplitEntry.TABLE_NAME, null, sv); // insert devuelve -1 si falla
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Override
    @Nullable
    public Expense getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.query(ExpenseEntry.TABLE_NAME, null,
                ExpenseEntry._ID + " = ?", new String[]{String.valueOf(id)},
                null, null, null)) {
            return c.moveToFirst() ? fromCursor(c) : null;
        }
    }

    /** Convierte la fila actual del cursor en un Expense. Las columnas que pueden ser NULL se comprueban. */
    private Expense fromCursor(Cursor c) {
        int groupIdx = c.getColumnIndexOrThrow(ExpenseEntry.COLUMN_GROUP_ID);
        Long groupId = c.isNull(groupIdx) ? null : c.getLong(groupIdx);
        long id = c.getLong(c.getColumnIndexOrThrow(ExpenseEntry._ID));
        String concept = c.getString(c.getColumnIndexOrThrow(ExpenseEntry.COLUMN_CONCEPT));
        long amountCents = c.getLong(c.getColumnIndexOrThrow(ExpenseEntry.COLUMN_AMOUNT_CENTS));
        // … resto de columnas, y las partes con otra consulta a expense_splits …
        return new Expense(id, groupId, concept, amountCents /* , … */);
    }

    // delete(...) y getOfMonth(...) siguen el mismo estilo: query/delete con "columna = ?" y argumentos.
}
```

## Varias escrituras de golpe (sincronización)

```java
SQLiteDatabase db = dbHelper.getWritableDatabase();
db.beginTransaction();
try {
    for (Expense e : response.getExpenses()) {
        if (e.isDeleted()) expenseDao.delete(e.getId());
        else expenseDao.upsert(e);
    }
    // … users, groups, members, settlements …
    db.setTransactionSuccessful();
} finally {
    db.endTransaction();
}
// Solo después de que la transacción vaya bien: guardar response.getServerTime() en sync_prefs.
```

Las transacciones de Android se pueden anidar: la de `upsert` queda dentro de esta y todo se confirma al final.

## Comprobar la base de datos

Android Studio → **App Inspection → Database Inspector** muestra las tablas del emulador en vivo.
