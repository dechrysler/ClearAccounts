package es.upm.clearaccounts.data.local.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import es.upm.clearaccounts.data.local.ClearAccountsContract.ExpenseEntry;
import es.upm.clearaccounts.data.local.ClearAccountsContract.ExpenseSplitEntry;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;

/**
 * Implementación SQLite de ExpenseDao.
 * Gestiona la tabla expenses y sus repartos en expense_splits dentro de transacciones.
 */
public class SQLiteExpenseDao implements ExpenseDao {

    private static final String ORDER_BY_DATE_DESC =
            ExpenseEntry.COLUMN_DATE + " DESC, " + ExpenseEntry._ID + " DESC";

    private static final String VISIBLE_WHERE =
            "(" + ExpenseEntry.COLUMN_GROUP_ID + " IS NULL AND " + ExpenseEntry.COLUMN_CREATED_BY + " = ?)"
            + " OR " + ExpenseEntry._ID + " IN ("
            + "SELECT " + ExpenseSplitEntry.COLUMN_EXPENSE_ID
            + " FROM " + ExpenseSplitEntry.TABLE_NAME
            + " WHERE " + ExpenseSplitEntry.COLUMN_USER_ID + " = ?)";

    private final ClearAccountsDbHelper dbHelper;

    /**
     * Crea el DAO asociado al helper de la base de datos.
     *
     * @param dbHelper instancia de ClearAccountsDbHelper
     */
    public SQLiteExpenseDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(Expense expense) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        // Guardamos el gasto y sustituimos sus partes en la misma transacción.
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put(ExpenseEntry._ID, expense.getId());

            // Si es un gasto compartido, guardamos el groupId; si es personal, ponemos null.
            if (expense.getGroupId() != null) {
                values.put(ExpenseEntry.COLUMN_GROUP_ID, expense.getGroupId());
            } else {
                values.putNull(ExpenseEntry.COLUMN_GROUP_ID);
            }

            values.put(ExpenseEntry.COLUMN_CREATED_BY, expense.getCreatedBy());
            values.put(ExpenseEntry.COLUMN_PAYER_ID, expense.getPayerId());
            values.put(ExpenseEntry.COLUMN_CATEGORY_ID, expense.getCategoryId());
            values.put(ExpenseEntry.COLUMN_CONCEPT, expense.getConcept());

            if (expense.getDescription() != null) {
                values.put(ExpenseEntry.COLUMN_DESCRIPTION, expense.getDescription());
            } else {
                values.putNull(ExpenseEntry.COLUMN_DESCRIPTION);
            }

            values.put(ExpenseEntry.COLUMN_AMOUNT_CENTS, expense.getAmountCents());
            values.put(ExpenseEntry.COLUMN_DATE, expense.getDate());
            values.put(ExpenseEntry.COLUMN_PAYMENT_METHOD, expense.getPaymentMethod().name());

            if (expense.getReceiptUrl() != null) {
                values.put(ExpenseEntry.COLUMN_RECEIPT_URL, expense.getReceiptUrl());
            } else {
                values.putNull(ExpenseEntry.COLUMN_RECEIPT_URL);
            }

            if (expense.getSplitType() != null) {
                values.put(ExpenseEntry.COLUMN_SPLIT_TYPE, expense.getSplitType().name());
            } else {
                values.putNull(ExpenseEntry.COLUMN_SPLIT_TYPE);
            }

            values.put(ExpenseEntry.COLUMN_CREATED_AT, expense.getCreatedAt());
            values.put(ExpenseEntry.COLUMN_UPDATED_AT, expense.getUpdatedAt());

            db.insertWithOnConflict(ExpenseEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
            db.delete(
                    ExpenseSplitEntry.TABLE_NAME,
                    ExpenseSplitEntry.COLUMN_EXPENSE_ID + " = ?",
                    new String[]{String.valueOf(expense.getId())});

            for (ExpenseSplit split : expense.getSplits()) {
                ContentValues splitValues = new ContentValues();
                splitValues.put(ExpenseSplitEntry.COLUMN_EXPENSE_ID, expense.getId());
                splitValues.put(ExpenseSplitEntry.COLUMN_USER_ID, split.getUserId());
                splitValues.put(ExpenseSplitEntry.COLUMN_AMOUNT_CENTS, split.getAmountCents());

                if (split.getPercentBp() != null) {
                    splitValues.put(ExpenseSplitEntry.COLUMN_PERCENT_BP, split.getPercentBp());
                } else {
                    splitValues.putNull(ExpenseSplitEntry.COLUMN_PERCENT_BP);
                }

                db.insert(ExpenseSplitEntry.TABLE_NAME, null, splitValues);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public void delete(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            String[] args = new String[]{String.valueOf(id)};
            db.delete(ExpenseSplitEntry.TABLE_NAME, ExpenseSplitEntry.COLUMN_EXPENSE_ID + " = ?", args);
            db.delete(ExpenseEntry.TABLE_NAME, ExpenseEntry._ID + " = ?", args);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Override
    @Nullable
    public Expense getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                ExpenseEntry.TABLE_NAME,
                null,
                ExpenseEntry._ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null)) {
            return cursor.moveToFirst() ? expenseFromCursor(db, cursor) : null;
        }
    }

    @Override
    public List<Expense> getByGroup(long groupId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        return queryExpenses(
                db,
                ExpenseEntry.COLUMN_GROUP_ID + " = ?",
                new String[]{String.valueOf(groupId)});
    }

    @Override
    public List<Expense> getAllVisible(long myUserId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String idArg = String.valueOf(myUserId);

        return queryExpenses(db, VISIBLE_WHERE, new String[]{idArg, idArg});
    }

    @Override
    public List<Expense> getOfMonth(long myUserId, int year, int month) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String idArg = String.valueOf(myUserId);
        String monthPrefix = String.format(Locale.US, "%04d-%02d-%%", year, month);
        String selection = "(" + VISIBLE_WHERE + ") AND " + ExpenseEntry.COLUMN_DATE + " LIKE ?";

        return queryExpenses(db, selection, new String[]{idArg, idArg, monthPrefix});
    }

    private List<Expense> queryExpenses(SQLiteDatabase db, String selection, String[] selectionArgs) {
        List<Expense> expenses = new ArrayList<>();
        try (Cursor cursor = db.query(
                ExpenseEntry.TABLE_NAME,
                null,
                selection,
                selectionArgs,
                null,
                null,
                ORDER_BY_DATE_DESC)) {
            while (cursor.moveToNext()) {
                expenses.add(expenseFromCursor(db, cursor));
            }
        }

        return expenses;
    }

    private Expense expenseFromCursor(SQLiteDatabase db, Cursor cursor) {
        long id = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry._ID));
        int groupIdx = cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_GROUP_ID);
        Long groupId = cursor.isNull(groupIdx) ? null : cursor.getLong(groupIdx);
        long createdBy = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_CREATED_BY));
        long payerId = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_PAYER_ID));
        long categoryId = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_CATEGORY_ID));
        String concept = cursor.getString(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_CONCEPT));
        int descIdx = cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_DESCRIPTION);
        String description = cursor.isNull(descIdx) ? null : cursor.getString(descIdx);
        long amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_AMOUNT_CENTS));
        String date = cursor.getString(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_DATE));
        PaymentMethod paymentMethod = PaymentMethod.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_PAYMENT_METHOD)));
        int receiptIdx = cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_RECEIPT_URL);
        String receiptUrl = cursor.isNull(receiptIdx) ? null : cursor.getString(receiptIdx);
        int splitTypeIdx = cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_SPLIT_TYPE);
        SplitType splitType = cursor.isNull(splitTypeIdx)
                ? null
                : SplitType.valueOf(cursor.getString(splitTypeIdx));
        long createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_CREATED_AT));
        long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseEntry.COLUMN_UPDATED_AT));

        List<ExpenseSplit> splits = groupId == null ? null : getSplitsForExpense(db, id);
        return new Expense(
                id, groupId, createdBy, payerId, categoryId, concept, description, amountCents,
                date, paymentMethod, receiptUrl, splitType, splits, createdAt, updatedAt, false);
    }

    private List<ExpenseSplit> getSplitsForExpense(SQLiteDatabase db, long expenseId) {
        List<ExpenseSplit> splits = new ArrayList<>();
        try (Cursor cursor = db.query(
                ExpenseSplitEntry.TABLE_NAME,
                null,
                ExpenseSplitEntry.COLUMN_EXPENSE_ID + " = ?",
                new String[]{String.valueOf(expenseId)},
                null,
                null,
                ExpenseSplitEntry.COLUMN_USER_ID + " ASC")) {
            while (cursor.moveToNext()) {
                long userId = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseSplitEntry.COLUMN_USER_ID));
                long amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(ExpenseSplitEntry.COLUMN_AMOUNT_CENTS));
                int percentIdx = cursor.getColumnIndexOrThrow(ExpenseSplitEntry.COLUMN_PERCENT_BP);
                Integer percentBp = cursor.isNull(percentIdx) ? null : cursor.getInt(percentIdx);
                splits.add(new ExpenseSplit(userId, amountCents, percentBp));
            }
        }

        return splits;
    }
}
