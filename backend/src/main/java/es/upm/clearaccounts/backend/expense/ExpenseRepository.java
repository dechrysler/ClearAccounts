package es.upm.clearaccounts.backend.expense;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code expenses}.
 */
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    /**
     * Busca un gasto activo (no borrado lógicamente) por su id.
     *
     * @param id identificador del gasto.
     * @return el gasto si existe y {@code deleted == false}.
     */
    Optional<Expense> findByIdAndDeletedFalse(Long id);

    /**
     * Devuelve todos los gastos de los grupos indicados, incluidos los borrados
     * lógicamente (sincronización).
     *
     * @param groupIds ids de los grupos.
     * @return gastos compartidos de esos grupos.
     */
    List<Expense> findByGroupIdIn(Collection<Long> groupIds);

    /**
     * Devuelve los gastos personales de un usuario, incluidos los borrados lógicamente.
     *
     * @param createdBy id del usuario.
     * @return gastos personales ({@code groupId == null}) creados por él.
     */
    List<Expense> findByGroupIdIsNullAndCreatedBy(Long createdBy);

}
