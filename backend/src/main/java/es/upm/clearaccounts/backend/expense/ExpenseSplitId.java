package es.upm.clearaccounts.backend.expense;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Clave primaria compuesta {@code (expense_id, user_id)} de {@link ExpenseSplit}.
 */
@Embeddable
public class ExpenseSplitId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "expense_id", nullable = false)
    private Long expenseId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Constructor vacío requerido por JPA. */
    protected ExpenseSplitId() {
    }

    /**
     * Crea la clave compuesta para una participación en un gasto compartido.
     *
     * @param expenseId id del gasto.
     * @param userId    id del participante.
     */
    public ExpenseSplitId(Long expenseId, Long userId) {
        this.expenseId = expenseId;
        this.userId = userId;
    }

    /** @return id del gasto. */
    public Long getExpenseId() {
        return expenseId;
    }

    /** @return id del usuario participante. */
    public Long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ExpenseSplitId other)) {
            return false;
        }
        return Objects.equals(expenseId, other.expenseId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(expenseId, userId);
    }

}
