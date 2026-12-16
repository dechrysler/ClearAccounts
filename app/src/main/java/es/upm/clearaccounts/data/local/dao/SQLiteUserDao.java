package es.upm.clearaccounts.data.local.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.local.ClearAccountsContract.UserEntry;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.model.User;

/**
 * Implementación SQLite de UserDao.
 */
public class SQLiteUserDao implements UserDao {

    private final ClearAccountsDbHelper dbHelper;

    /**
     * Crea el DAO asociado al helper de la base de datos.
     *
     * @param dbHelper instancia de ClearAccountsDbHelper
     */
    public SQLiteUserDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(User user) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(UserEntry._ID, user.getId());
        values.put(UserEntry.COLUMN_NAME, user.getName());
        values.put(UserEntry.COLUMN_EMAIL, user.getEmail());

        if (user.getAvatarUrl() != null) {
            values.put(UserEntry.COLUMN_AVATAR_URL, user.getAvatarUrl());
        } else {
            values.putNull(UserEntry.COLUMN_AVATAR_URL);
        }

        values.put(UserEntry.COLUMN_UPDATED_AT, user.getUpdatedAt());

        db.insertWithOnConflict(UserEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    @Nullable
    public User getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                UserEntry.TABLE_NAME,
                null,
                UserEntry._ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null)) {
            return cursor.moveToFirst() ? fromCursor(cursor) : null;
        }
    }

    @Override
    public List<User> getAll() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<User> users = new ArrayList<>();
        try (Cursor cursor = db.query(
                UserEntry.TABLE_NAME,
                null,
                null,
                null,
                null,
                null,
                UserEntry.COLUMN_NAME + " ASC")) {
            while (cursor.moveToNext()) {
                users.add(fromCursor(cursor));
            }
        }

        return users;
    }

    private User fromCursor(Cursor cursor) {
        long id = cursor.getLong(cursor.getColumnIndexOrThrow(UserEntry._ID));
        String name = cursor.getString(cursor.getColumnIndexOrThrow(UserEntry.COLUMN_NAME));
        String email = cursor.getString(cursor.getColumnIndexOrThrow(UserEntry.COLUMN_EMAIL));
        int avatarIdx = cursor.getColumnIndexOrThrow(UserEntry.COLUMN_AVATAR_URL);
        String avatarUrl = cursor.isNull(avatarIdx) ? null : cursor.getString(avatarIdx);
        long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(UserEntry.COLUMN_UPDATED_AT));

        return new User(id, name, email, avatarUrl, updatedAt);
    }
}
