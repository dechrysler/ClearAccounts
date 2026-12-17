package es.upm.clearaccounts.data.local;

import android.provider.BaseColumns;

/**
 * Nombres de tablas, columnas y sentencias CREATE TABLE de la base de datos local SQLite.
 * Esta clase no se instancia, solo tiene constantes estaticas.
 */
public final class ClearAccountsContract {

    private ClearAccountsContract() {
    }

    /** Tabla de usuarios visibles. Al ser local, unicamente incluye yo y personas de mis grupos. */
    public static final class UserEntry implements BaseColumns {
        public static final String TABLE_NAME = "users";
        public static final String COLUMN_NAME = "name";
        public static final String COLUMN_EMAIL = "email";
        public static final String COLUMN_AVATAR_URL = "avatar_url";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + _ID + " INTEGER PRIMARY KEY, "
                + COLUMN_NAME + " TEXT NOT NULL, "
                + COLUMN_EMAIL + " TEXT NOT NULL, "
                + COLUMN_AVATAR_URL + " TEXT, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL)";

        private UserEntry() {
        }
    }

    /** Tabla de categorias descargadas del servidor. */
    public static final class CategoryEntry implements BaseColumns {
        public static final String TABLE_NAME = "categories";
        public static final String COLUMN_NAME = "name";
        public static final String COLUMN_ICON_URL = "icon_url";
        public static final String COLUMN_COLOR_HEX = "color_hex";
        public static final String COLUMN_SORT_ORDER = "sort_order";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + _ID + " INTEGER PRIMARY KEY, "
                + COLUMN_NAME + " TEXT NOT NULL, "
                + COLUMN_ICON_URL + " TEXT NOT NULL, "
                + COLUMN_COLOR_HEX + " TEXT NOT NULL, "
                + COLUMN_SORT_ORDER + " INTEGER NOT NULL)";

        private CategoryEntry() {
        }
    }

    /** Tabla de grupos de gastos compartidos. */
    public static final class GroupEntry implements BaseColumns {
        public static final String TABLE_NAME = "expense_groups";
        public static final String COLUMN_NAME = "name";
        public static final String COLUMN_TYPE = "type";
        public static final String COLUMN_IMAGE_URL = "image_url";
        public static final String COLUMN_INVITE_CODE = "invite_code";
        public static final String COLUMN_CREATED_BY = "created_by";
        public static final String COLUMN_CO_OWNER_ID = "co_owner_id";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + _ID + " INTEGER PRIMARY KEY, "
                + COLUMN_NAME + " TEXT NOT NULL, "
                + COLUMN_TYPE + " TEXT NOT NULL, "
                + COLUMN_IMAGE_URL + " TEXT, "
                + COLUMN_INVITE_CODE + " TEXT NOT NULL, "
                + COLUMN_CREATED_BY + " INTEGER NOT NULL, "
                + COLUMN_CO_OWNER_ID + " INTEGER, "
                + COLUMN_CREATED_AT + " INTEGER NOT NULL, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL)";

        private GroupEntry() {
        }
    }

    /** Miembros de cada grupo. 
     *  No hace falta un ID, la clave única es (group_id, user_id). */
    public static final class GroupMemberEntry {
        public static final String TABLE_NAME = "group_members";
        public static final String COLUMN_GROUP_ID = "group_id";
        public static final String COLUMN_USER_ID = "user_id";
        public static final String COLUMN_JOINED_AT = "joined_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + COLUMN_GROUP_ID + " INTEGER NOT NULL, "
                + COLUMN_USER_ID + " INTEGER NOT NULL, "
                + COLUMN_JOINED_AT + " INTEGER NOT NULL, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL, "
                + "UNIQUE (" + COLUMN_GROUP_ID + ", " + COLUMN_USER_ID + ") ON CONFLICT REPLACE)";

        private GroupMemberEntry() {
        }
    }

    /** Tabla de gastos personales y compartidos. */
    public static final class ExpenseEntry implements BaseColumns {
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
                + _ID + " INTEGER PRIMARY KEY, "
                + COLUMN_GROUP_ID + " INTEGER, "
                + COLUMN_CREATED_BY + " INTEGER NOT NULL, "
                + COLUMN_PAYER_ID + " INTEGER NOT NULL, "
                + COLUMN_CATEGORY_ID + " INTEGER NOT NULL, "
                + COLUMN_CONCEPT + " TEXT NOT NULL, "
                + COLUMN_DESCRIPTION + " TEXT, "
                + COLUMN_AMOUNT_CENTS + " INTEGER NOT NULL, "
                + COLUMN_DATE + " TEXT NOT NULL, "
                + COLUMN_PAYMENT_METHOD + " TEXT NOT NULL, "
                + COLUMN_RECEIPT_URL + " TEXT, "
                + COLUMN_SPLIT_TYPE + " TEXT, "
                + COLUMN_CREATED_AT + " INTEGER NOT NULL, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL)";

        private ExpenseEntry() {
        }
    }

    /** Partes de un gasto compartido. 
     *  No hace falta un ID, la clave única es (expense_id, user_id). */
    public static final class ExpenseSplitEntry {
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

        private ExpenseSplitEntry() {
        }
    }

    /** Tabla de liquidaciones entre miembros de un grupo. */
    public static final class SettlementEntry implements BaseColumns {
        public static final String TABLE_NAME = "settlements";
        public static final String COLUMN_GROUP_ID = "group_id";
        public static final String COLUMN_FROM_USER_ID = "from_user_id";
        public static final String COLUMN_TO_USER_ID = "to_user_id";
        public static final String COLUMN_AMOUNT_CENTS = "amount_cents";
        public static final String COLUMN_DATE = "settlement_date";
        public static final String COLUMN_NOTE = "note";
        public static final String COLUMN_CREATED_BY = "created_by";
        public static final String COLUMN_CREATED_AT = "created_at";
        public static final String COLUMN_UPDATED_AT = "updated_at";

        static final String SQL_CREATE = "CREATE TABLE " + TABLE_NAME + " ("
                + _ID + " INTEGER PRIMARY KEY, "
                + COLUMN_GROUP_ID + " INTEGER NOT NULL, "
                + COLUMN_FROM_USER_ID + " INTEGER NOT NULL, "
                + COLUMN_TO_USER_ID + " INTEGER NOT NULL, "
                + COLUMN_AMOUNT_CENTS + " INTEGER NOT NULL, "
                + COLUMN_DATE + " TEXT NOT NULL, "
                + COLUMN_NOTE + " TEXT, "
                + COLUMN_CREATED_BY + " INTEGER NOT NULL, "
                + COLUMN_CREATED_AT + " INTEGER NOT NULL, "
                + COLUMN_UPDATED_AT + " INTEGER NOT NULL)";

        private SettlementEntry() {
        }
    }
}
