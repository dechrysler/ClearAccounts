package es.upm.clearaccounts.data.local.dao;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Category;

/**
 * Operaciones locales sobre la tabla de categorías en SQLite.
 */
public interface CategoryDao {

    /** Inserta o reemplaza una categoría recibida del servidor. */
    void upsert(Category category);

    /** Devuelve una categoría por su id o null si no existe en caché. */
    @Nullable
    Category getById(long id);

    /** Devuelve todas las categorías ordenadas por sort_order ascendente. */
    List<Category> getAll();
}
