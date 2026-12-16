package es.upm.clearaccounts.data.local.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.local.ClearAccountsContract.CategoryEntry;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.model.Category;

/**
 * Implementación SQLite de CategoryDao.
 */
public class SQLiteCategoryDao implements CategoryDao {

    private final ClearAccountsDbHelper dbHelper;

    /**
     * Crea el DAO asociado al helper de la base de datos.
     *
     * @param dbHelper instancia de ClearAccountsDbHelper
     */
    public SQLiteCategoryDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(Category category) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(CategoryEntry._ID, category.getId());
        values.put(CategoryEntry.COLUMN_NAME, category.getName());
        values.put(CategoryEntry.COLUMN_ICON_URL, category.getIconUrl());
        values.put(CategoryEntry.COLUMN_COLOR_HEX, category.getColorHex());
        values.put(CategoryEntry.COLUMN_SORT_ORDER, category.getSortOrder());

        db.insertWithOnConflict(CategoryEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    @Nullable
    public Category getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                CategoryEntry.TABLE_NAME,
                null,
                CategoryEntry._ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null)) {
            return cursor.moveToFirst() ? fromCursor(cursor) : null;
        }
    }

    @Override
    public List<Category> getAll() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<Category> categories = new ArrayList<>();
        try (Cursor cursor = db.query(
                CategoryEntry.TABLE_NAME,
                null,
                null,
                null,
                null,
                null,
                CategoryEntry.COLUMN_SORT_ORDER + " ASC")) {
            while (cursor.moveToNext()) {
                categories.add(fromCursor(cursor));
            }
        }
        return categories;
    }

    private Category fromCursor(Cursor cursor) {
        long id = cursor.getLong(cursor.getColumnIndexOrThrow(CategoryEntry._ID));
        String name = cursor.getString(cursor.getColumnIndexOrThrow(CategoryEntry.COLUMN_NAME));
        String iconUrl = cursor.getString(cursor.getColumnIndexOrThrow(CategoryEntry.COLUMN_ICON_URL));
        String colorHex = cursor.getString(cursor.getColumnIndexOrThrow(CategoryEntry.COLUMN_COLOR_HEX));
        int sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow(CategoryEntry.COLUMN_SORT_ORDER));
        return new Category(id, name, iconUrl, colorHex, sortOrder);
    }
}
