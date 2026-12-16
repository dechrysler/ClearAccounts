package es.upm.clearaccounts.data.local.dao;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Expense;

/**
 * Operaciones locales sobre gastos y sus repartos en SQLite.
 */
public interface ExpenseDao {

    /** Inserta o reemplaza un gasto junto con todas sus partes en una transacción. */
    void upsert(Expense expense);

    /** Borra un gasto y todas sus partes en una transacción. */
    void delete(long id);

    /** Devuelve un gasto con sus partes por su id o null si no existe en caché. */
    @Nullable
    Expense getById(long id);

    /** Devuelve los gastos de un grupo ordenados por fecha descendente. */
    List<Expense> getByGroup(long groupId);

    /**
     * Devuelve los gastos personales del usuario y los compartidos en los que participa,
     * ordenados por fecha descendente.
     */
    List<Expense> getAllVisible(long myUserId);

    /**
     * Devuelve los gastos personales del usuario y los compartidos en los que participa
     * correspondientes a un mes concreto, ordenados por fecha descendente.
     *
     * @param myUserId id del usuario actual
     * @param year año de cuatro cifras (por ejemplo, 2026)
     * @param month mes de 1 a 12
     * @return lista de gastos del mes ordenados del más reciente al más antiguo
     */
    List<Expense> getOfMonth(long myUserId, int year, int month);
}
