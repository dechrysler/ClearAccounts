package es.upm.clearaccounts.backend.expense;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Parte de un participante en un gasto compartido: tabla {@code expense_splits}
 * (docs/modelo-datos-y-api.md §2).
 */
@Entity
@Table(name = "expense_splits")
public class ExpenseSplit {

    @EmbeddedId
    private ExpenseSplitId id;

    /** Parte que corresponde al participante, en céntimos (>= 0). */
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    /** Porcentaje en puntos básicos (100 % = 10000) solo si {@code splitType == PERCENT}. */
    @Column(name = "percent_bp")
    private Integer percentBp;

    /** Constructor vacío requerido por JPA. */
    protected ExpenseSplit() {
    }

    /**
     * Crea una fila de reparto para un gasto compartido.
     *
     * @param expenseId   id del gasto.
     * @param userId      id del participante.
     * @param amountCents importe asignado en céntimos.
     * @param percentBp   porcentaje en puntos básicos o {@code null}.
     */
    public ExpenseSplit(Long expenseId, Long userId, long amountCents, Integer percentBp) {
        this.id = new ExpenseSplitId(expenseId, userId);
        this.amountCents = amountCents;
        this.percentBp = percentBp;
    }

    /** @return clave compuesta {@code (expenseId, userId)}. */
    public ExpenseSplitId getId() {
        return id;
    }

    /** @return importe en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** @return puntos básicos o {@code null}. */
    public Integer getPercentBp() {
        return percentBp;
    }

}
