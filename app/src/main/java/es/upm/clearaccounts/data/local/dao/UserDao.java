package es.upm.clearaccounts.data.local.dao;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.User;

/**
 * Operaciones locales sobre la tabla de usuarios en SQLite.
 */
public interface UserDao {

    /** Inserta o reemplaza un usuario recibido del servidor. */
    void upsert(User user);

    /** Devuelve un usuario por su id o null si no existe en caché. */
    @Nullable
    User getById(long id);

    /** Devuelve todos los usuarios guardados en caché ordenados por nombre. */
    List<User> getAll();
}
