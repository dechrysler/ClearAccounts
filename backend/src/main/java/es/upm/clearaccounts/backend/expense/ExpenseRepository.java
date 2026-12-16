package es.upm.clearaccounts.backend.expense;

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

}
