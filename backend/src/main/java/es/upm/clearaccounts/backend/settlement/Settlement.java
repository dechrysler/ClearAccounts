package es.upm.clearaccounts.backend.settlement;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un pago entre dos miembros de un grupo que salda parte de una deuda: tabla
 * {@code settlements} (docs/modelo-datos-y-api.md §2).
 *
 * <p>El borrado es lógico ({@code deleted = true}) para que la sincronización pueda
 * propagar la eliminación a los móviles.</p>
 */
@Entity
@Table(name = "settlements")
public class Settlement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    /** Usuario que paga. */
    @Column(name = "from_user_id", nullable = false)
    private Long fromUserId;

    /** Usuario que recibe. */
    @Column(name = "to_user_id", nullable = false)
    private Long toUserId;

    /** Importe en céntimos de euro (> 0). */
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;

    @Column(name = "settlement_date", nullable = false)
    private LocalDate settlementDate;

    @Column(length = 100)
    private String note;

    /** Usuario que creó la liquidación (único que puede borrarla). */
    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private long createdAt;

    @Column(name = "updated_at", nullable = false)
    private long updatedAt;

    @Column(nullable = false)
    private boolean deleted;

    /** Constructor vacío requerido por JPA. */
    protected Settlement() {
    }

    /**
     * Crea una liquidación nueva con marcas de tiempo del servidor y {@code deleted = false}.
     *
     * @param groupId        id del grupo.
     * @param fromUserId     id de quien paga.
     * @param toUserId       id de quien recibe.
     * @param amountCents    importe en céntimos.
     * @param settlementDate fecha de la liquidación.
     * @param note           nota opcional ya normalizada.
     * @param createdBy      id del usuario creador.
     */
    public Settlement(Long groupId, Long fromUserId, Long toUserId, long amountCents,
            LocalDate settlementDate, String note, Long createdBy) {
        this.groupId = groupId;
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
        this.amountCents = amountCents;
        this.settlementDate = settlementDate;
        this.note = note;
        this.createdBy = createdBy;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
        this.deleted = false;
    }

    /** Marca la liquidación como borrada lógicamente y actualiza {@code updatedAt}. */
    public void markDeleted() {
        this.deleted = true;
        this.updatedAt = System.currentTimeMillis();
    }

    /** @return id generado por la base de datos. */
    public Long getId() {
        return id;
    }

    /** @return id del grupo. */
    public Long getGroupId() {
        return groupId;
    }

    /** @return id de quien paga. */
    public Long getFromUserId() {
        return fromUserId;
    }

    /** @return id de quien recibe. */
    public Long getToUserId() {
        return toUserId;
    }

    /** @return importe en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** @return fecha de la liquidación. */
    public LocalDate getSettlementDate() {
        return settlementDate;
    }

    /** @return nota opcional o {@code null}. */
    public String getNote() {
        return note;
    }

    /** @return id del creador. */
    public Long getCreatedBy() {
        return createdBy;
    }

    /** @return milisegundos de creación. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** @return milisegundos de última modificación. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** @return {@code true} si está borrada lógicamente. */
    public boolean isDeleted() {
        return deleted;
    }

}
