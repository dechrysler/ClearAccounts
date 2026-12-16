package es.upm.clearaccounts.backend.expense;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code expense_splits}.
 */
public interface ExpenseSplitRepository extends JpaRepository<ExpenseSplit, ExpenseSplitId> {

    /**
     * Devuelve todas las partes de un gasto ordenadas por {@code user_id} ascendente.
     *
     * @param expenseId id del gasto.
     * @return lista ordenada de participaciones.
     */
    List<ExpenseSplit> findByIdExpenseIdOrderByIdUserIdAsc(Long expenseId);

    /**
     * Borra todas las partes de un gasto (usado al sustituir el reparto en una edición).
     *
     * @param expenseId id del gasto.
     */
    void deleteByIdExpenseId(Long expenseId);

    /**
     * Devuelve las partes de varios gastos (usado por la sincronización para evitar una
     * consulta por gasto).
     *
     * @param expenseIds ids de los gastos.
     * @return partes de esos gastos.
     */
    List<ExpenseSplit> findByIdExpenseIdIn(Collection<Long> expenseIds);

}
