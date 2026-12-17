package es.upm.clearaccounts.data.local.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.local.ClearAccountsContract.SettlementEntry;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.model.Settlement;

/**
 * Implementación SQLite de SettlementDao.
 */
public class SQLiteSettlementDao implements SettlementDao {

    private final ClearAccountsDbHelper dbHelper;

    /**
     * Crea el DAO asociado al helper de la base de datos.
     *
     * @param dbHelper instancia de ClearAccountsDbHelper
     */
    public SQLiteSettlementDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(Settlement settlement) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(SettlementEntry._ID, settlement.getId());
        values.put(SettlementEntry.COLUMN_GROUP_ID, settlement.getGroupId());
        values.put(SettlementEntry.COLUMN_FROM_USER_ID, settlement.getFromUserId());
        values.put(SettlementEntry.COLUMN_TO_USER_ID, settlement.getToUserId());
        values.put(SettlementEntry.COLUMN_AMOUNT_CENTS, settlement.getAmountCents());
        values.put(SettlementEntry.COLUMN_DATE, settlement.getDate());

        if (settlement.getNote() != null) {
            values.put(SettlementEntry.COLUMN_NOTE, settlement.getNote());
        } else {
            values.putNull(SettlementEntry.COLUMN_NOTE);
        }

        values.put(SettlementEntry.COLUMN_CREATED_BY, settlement.getCreatedBy());
        values.put(SettlementEntry.COLUMN_CREATED_AT, settlement.getCreatedAt());
        values.put(SettlementEntry.COLUMN_UPDATED_AT, settlement.getUpdatedAt());

        db.insertWithOnConflict(SettlementEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    public void delete(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete(SettlementEntry.TABLE_NAME, SettlementEntry._ID + " = ?", new String[]{String.valueOf(id)});
    }

    @Override
    @Nullable
    public Settlement getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                SettlementEntry.TABLE_NAME,
                null,
                SettlementEntry._ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null)) {
            return cursor.moveToFirst() ? fromCursor(cursor) : null;
        }
    }

    @Override
    public List<Settlement> getByGroup(long groupId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<Settlement> settlements = new ArrayList<>();
        try (Cursor cursor = db.query(
                SettlementEntry.TABLE_NAME,
                null,
                SettlementEntry.COLUMN_GROUP_ID + " = ?",
                new String[]{String.valueOf(groupId)},
                null,
                null,
                SettlementEntry.COLUMN_DATE + " DESC, " + SettlementEntry._ID + " DESC")) {
            while (cursor.moveToNext()) {
                settlements.add(fromCursor(cursor));
            }
        }

        return settlements;
    }

    @Override
    public List<Settlement> getBetween(long groupId, long userA, long userB) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<Settlement> settlements = new ArrayList<>();
        // Los pagos pueden ir en cualquiera de los dos sentidos entre userA y userB.
        String selection = SettlementEntry.COLUMN_GROUP_ID + " = ? AND (("
                + SettlementEntry.COLUMN_FROM_USER_ID + " = ? AND "
                + SettlementEntry.COLUMN_TO_USER_ID + " = ?) OR ("
                + SettlementEntry.COLUMN_FROM_USER_ID + " = ? AND "
                + SettlementEntry.COLUMN_TO_USER_ID + " = ?))";
        String[] args = new String[]{
                String.valueOf(groupId),
                String.valueOf(userA), String.valueOf(userB),
                String.valueOf(userB), String.valueOf(userA)};
        try (Cursor cursor = db.query(
                SettlementEntry.TABLE_NAME,
                null,
                selection,
                args,
                null,
                null,
                SettlementEntry.COLUMN_DATE + " DESC, " + SettlementEntry._ID + " DESC")) {
            while (cursor.moveToNext()) {
                settlements.add(fromCursor(cursor));
            }
        }

        return settlements;
    }

    private Settlement fromCursor(Cursor cursor) {
        long id = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry._ID));
        long groupId = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_GROUP_ID));
        long fromUserId = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_FROM_USER_ID));
        long toUserId = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_TO_USER_ID));
        long amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_AMOUNT_CENTS));
        String date = cursor.getString(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_DATE));
        int noteIdx = cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_NOTE);
        String note = cursor.isNull(noteIdx) ? null : cursor.getString(noteIdx);
        long createdBy = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_CREATED_BY));
        long createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_CREATED_AT));
        long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(SettlementEntry.COLUMN_UPDATED_AT));

        return new Settlement(
                id, groupId, fromUserId, toUserId, amountCents, date, note, createdBy,
                createdAt, updatedAt, false);
    }
}
