package es.upm.clearaccounts.backend.expense;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un gasto personal o compartido: tabla {@code expenses} (docs/modelo-datos-y-api.md §2).
 *
 * <p>Los gastos personales tienen {@code groupId} y {@code splitType} a {@code null}, y
 * {@code payerId == createdBy}. El borrado es lógico ({@code deleted = true}) para que la
 * sincronización pueda propagar la eliminación a los móviles.</p>
 */
@Entity
@Table(name = "expenses")
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id del grupo si es compartido; {@code null} si es personal. */
    @Column(name = "group_id")
    private Long groupId;

    /** Usuario que creó el gasto (único que puede editarlo o borrarlo). */
    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    /** Usuario que pagó el gasto (en los personales coincide con {@code createdBy}). */
    @Column(name = "payer_id", nullable = false)
    private Long payerId;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(nullable = false, length = 60)
    private String concept;

    @Column(length = 300)
    private String description;

    /** Importe total en céntimos de euro (> 0). */
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 10)
    private PaymentMethod paymentMethod;

    /** Ruta relativa de la foto del ticket (p. ej. {@code images/9be2d0.jpg}) o {@code null}. */
    @Column(name = "receipt_url", length = 300)
    private String receiptUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "split_type", length = 8)
    private SplitType splitType;

    @Column(name = "created_at", nullable = false)
    private long createdAt;

    @Column(name = "updated_at", nullable = false)
    private long updatedAt;

    @Column(nullable = false)
    private boolean deleted;

    /** Constructor vacío requerido por JPA. */
    protected Expense() {
    }

    /**
     * Crea un gasto nuevo con marcas de tiempo del servidor y {@code deleted = false}.
     *
     * @param groupId       id del grupo o {@code null} si es personal.
     * @param createdBy     id del usuario creador.
     * @param payerId       id del usuario pagador.
     * @param categoryId    id de la categoría.
     * @param concept       concepto ya normalizado.
     * @param description   descripción opcional ya normalizada.
     * @param amountCents   importe en céntimos.
     * @param expenseDate   fecha del gasto.
     * @param paymentMethod método de pago.
     * @param receiptUrl    ruta relativa del ticket o {@code null}.
     * @param splitType     tipo de reparto o {@code null} si es personal.
     */
    public Expense(Long groupId, Long createdBy, Long payerId, Long categoryId, String concept,
            String description, long amountCents, LocalDate expenseDate, PaymentMethod paymentMethod,
            String receiptUrl, SplitType splitType) {
        this.groupId = groupId;
        this.createdBy = createdBy;
        this.payerId = payerId;
        this.categoryId = categoryId;
        this.concept = concept;
        this.description = description;
        this.amountCents = amountCents;
        this.expenseDate = expenseDate;
        this.paymentMethod = paymentMethod;
        this.receiptUrl = receiptUrl;
        this.splitType = splitType;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
        this.deleted = false;
    }

    /**
     * Actualiza los campos editables del gasto (nunca {@code groupId} ni {@code createdBy})
     * y refresca {@code updatedAt} con el reloj del servidor.
     */
    public void update(Long payerId, Long categoryId, String concept, String description,
            long amountCents, LocalDate expenseDate, PaymentMethod paymentMethod,
            String receiptUrl, SplitType splitType) {
        this.payerId = payerId;
        this.categoryId = categoryId;
        this.concept = concept;
        this.description = description;
        this.amountCents = amountCents;
        this.expenseDate = expenseDate;
        this.paymentMethod = paymentMethod;
        this.receiptUrl = receiptUrl;
        this.splitType = splitType;
        this.updatedAt = System.currentTimeMillis();
    }

    /** Marca el gasto como borrado lógicamente y actualiza {@code updatedAt}. */
    public void markDeleted() {
        this.deleted = true;
        this.updatedAt = System.currentTimeMillis();
    }

    /** @return id generado por la base de datos. */
    public Long getId() {
        return id;
    }

    /** @return id del grupo o {@code null} si es personal. */
    public Long getGroupId() {
        return groupId;
    }

    /** @return id del creador del gasto. */
    public Long getCreatedBy() {
        return createdBy;
    }

    /** @return id de quien pagó el gasto. */
    public Long getPayerId() {
        return payerId;
    }

    /** @return id de la categoría. */
    public Long getCategoryId() {
        return categoryId;
    }

    /** @return concepto del gasto. */
    public String getConcept() {
        return concept;
    }

    /** @return descripción opcional o {@code null}. */
    public String getDescription() {
        return description;
    }

    /** @return importe total en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** @return fecha del gasto. */
    public LocalDate getExpenseDate() {
        return expenseDate;
    }

    /** @return método de pago. */
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    /** @return ruta relativa del ticket o {@code null}. */
    public String getReceiptUrl() {
        return receiptUrl;
    }

    /** @return tipo de reparto o {@code null} si es personal. */
    public SplitType getSplitType() {
        return splitType;
    }

    /** @return milisegundos de creación. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** @return milisegundos de última modificación. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** @return {@code true} si está borrado lógicamente. */
    public boolean isDeleted() {
        return deleted;
    }

}
