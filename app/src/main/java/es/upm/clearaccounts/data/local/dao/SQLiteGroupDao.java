package es.upm.clearaccounts.data.local.dao;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.data.local.ClearAccountsContract.GroupEntry;
import es.upm.clearaccounts.data.local.ClearAccountsContract.GroupMemberEntry;
import es.upm.clearaccounts.data.local.ClearAccountsDbHelper;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupMember;
import es.upm.clearaccounts.data.model.GroupType;

/**
 * Implementación SQLite de GroupDao.
 * Gestiona tanto la tabla expense_groups como sus miembros en group_members.
 */
public class SQLiteGroupDao implements GroupDao {

    private final ClearAccountsDbHelper dbHelper;

    /**
     * Crea el DAO asociado al helper de la base de datos.
     *
     * @param dbHelper instancia de ClearAccountsDbHelper
     */
    public SQLiteGroupDao(ClearAccountsDbHelper dbHelper) {
        this.dbHelper = dbHelper;
    }

    @Override
    public void upsert(Group group) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(GroupEntry._ID, group.getId());
        values.put(GroupEntry.COLUMN_NAME, group.getName());
        values.put(GroupEntry.COLUMN_TYPE, group.getType().name());
        if (group.getImageUrl() != null) {
            values.put(GroupEntry.COLUMN_IMAGE_URL, group.getImageUrl());
        } else {
            values.putNull(GroupEntry.COLUMN_IMAGE_URL);
        }
        values.put(GroupEntry.COLUMN_INVITE_CODE, group.getInviteCode());
        values.put(GroupEntry.COLUMN_CREATED_BY, group.getCreatedBy());
        if (group.getCoOwnerId() != null) {
            values.put(GroupEntry.COLUMN_CO_OWNER_ID, group.getCoOwnerId());
        } else {
            values.putNull(GroupEntry.COLUMN_CO_OWNER_ID);
        }
        values.put(GroupEntry.COLUMN_CREATED_AT, group.getCreatedAt());
        values.put(GroupEntry.COLUMN_UPDATED_AT, group.getUpdatedAt());

        db.insertWithOnConflict(GroupEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    public void delete(long groupId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        // Borramos el grupo y sus miembros juntos para no dejar filas huérfanas.
        db.beginTransaction();
        try {
            String[] args = new String[]{String.valueOf(groupId)};
            db.delete(GroupMemberEntry.TABLE_NAME, GroupMemberEntry.COLUMN_GROUP_ID + " = ?", args);
            db.delete(GroupEntry.TABLE_NAME, GroupEntry._ID + " = ?", args);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @Override
    @Nullable
    public Group getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor cursor = db.query(
                GroupEntry.TABLE_NAME,
                null,
                GroupEntry._ID + " = ?",
                new String[]{String.valueOf(id)},
                null,
                null,
                null)) {
            return cursor.moveToFirst() ? groupFromCursor(cursor) : null;
        }
    }

    @Override
    public List<Group> getAll() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<Group> groups = new ArrayList<>();
        try (Cursor cursor = db.query(
                GroupEntry.TABLE_NAME,
                null,
                null,
                null,
                null,
                null,
                GroupEntry.COLUMN_NAME + " ASC")) {
            while (cursor.moveToNext()) {
                groups.add(groupFromCursor(cursor));
            }
        }

        return groups;
    }

    @Override
    public void upsertMember(GroupMember member) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(GroupMemberEntry.COLUMN_GROUP_ID, member.getGroupId());
        values.put(GroupMemberEntry.COLUMN_USER_ID, member.getUserId());
        values.put(GroupMemberEntry.COLUMN_JOINED_AT, member.getJoinedAt());
        values.put(GroupMemberEntry.COLUMN_UPDATED_AT, member.getUpdatedAt());

        db.insertWithOnConflict(GroupMemberEntry.TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @Override
    public List<GroupMember> getMembers(long groupId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<GroupMember> members = new ArrayList<>();
        try (Cursor cursor = db.query(
                GroupMemberEntry.TABLE_NAME,
                null,
                GroupMemberEntry.COLUMN_GROUP_ID + " = ?",
                new String[]{String.valueOf(groupId)},
                null,
                null,
                GroupMemberEntry.COLUMN_USER_ID + " ASC")) {
            while (cursor.moveToNext()) {
                members.add(memberFromCursor(cursor));
            }
        }

        return members;
    }

    private Group groupFromCursor(Cursor cursor) {
        long id = cursor.getLong(cursor.getColumnIndexOrThrow(GroupEntry._ID));
        String name = cursor.getString(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_NAME));
        GroupType type = GroupType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_TYPE)));
        int imageIdx = cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_IMAGE_URL);
        String imageUrl = cursor.isNull(imageIdx) ? null : cursor.getString(imageIdx);
        String inviteCode = cursor.getString(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_INVITE_CODE));
        long createdBy = cursor.getLong(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_CREATED_BY));
        int coOwnerIdx = cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_CO_OWNER_ID);
        Long coOwnerId = cursor.isNull(coOwnerIdx) ? null : cursor.getLong(coOwnerIdx);
        long createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_CREATED_AT));
        long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(GroupEntry.COLUMN_UPDATED_AT));

        return new Group(id, name, type, imageUrl, inviteCode, createdBy, coOwnerId,
                createdAt, updatedAt, false);
    }

    private GroupMember memberFromCursor(Cursor cursor) {
        long groupId = cursor.getLong(cursor.getColumnIndexOrThrow(GroupMemberEntry.COLUMN_GROUP_ID));
        long userId = cursor.getLong(cursor.getColumnIndexOrThrow(GroupMemberEntry.COLUMN_USER_ID));
        long joinedAt = cursor.getLong(cursor.getColumnIndexOrThrow(GroupMemberEntry.COLUMN_JOINED_AT));
        long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(GroupMemberEntry.COLUMN_UPDATED_AT));

        return new GroupMember(groupId, userId, joinedAt, updatedAt);
    }
}
