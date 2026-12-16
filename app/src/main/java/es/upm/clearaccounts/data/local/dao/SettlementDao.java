package es.upm.clearaccounts.data.local.dao;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Settlement;

/**
 * Operaciones locales sobre la tabla de liquidaciones en SQLite.
 */
public interface SettlementDao {

    /** Inserta o reemplaza una liquidación recibida del servidor. */
    void upsert(Settlement settlement);

    /** Borra una liquidación por su id. */
    void delete(long id);

    /** Devuelve una liquidación por su id o null si no existe en caché. */
    @Nullable
    Settlement getById(long id);

    /** Devuelve las liquidaciones de un grupo ordenadas por fecha descendente. */
    List<Settlement> getByGroup(long groupId);
}
