package es.upm.clearaccounts.data.local.dao;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupMember;

/**
 * Operaciones locales sobre grupos y sus miembros en SQLite.
 */
public interface GroupDao {

    /** Inserta o reemplaza un grupo recibido del servidor. */
    void upsert(Group group);

    /** Borra un grupo y todos sus miembros en la misma transacción. */
    void delete(long groupId);

    /** Devuelve un grupo por su id o null si no existe en caché. */
    @Nullable
    Group getById(long id);

    /** Devuelve todos los grupos guardados ordenados por nombre. */
    List<Group> getAll();

    /** Inserta o reemplaza un miembro dentro de un grupo. */
    void upsertMember(GroupMember member);

    /** Devuelve todos los miembros de un grupo ordenados por id de usuario. */
    List<GroupMember> getMembers(long groupId);
}
