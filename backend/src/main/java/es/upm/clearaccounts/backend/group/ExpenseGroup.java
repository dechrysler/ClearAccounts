package es.upm.clearaccounts.backend.group;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un grupo de gastos compartidos: tabla {@code expense_groups}
 * (docs/modelo-datos-y-api.md §2).
 *
 * <p>{@code GROUP} es palabra reservada en SQL; por eso la tabla se llama
 * {@code expense_groups}. Cada grupo tiene un {@code invite_code} único de 6 dígitos que
 * nunca cambia.</p>
 */
@Entity
@Table(name = "expense_groups")
public class ExpenseGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private GroupType type;

    /** Ruta relativa de la imagen del grupo (p. ej. {@code images/3fa1c2.jpg}) o {@code null}. */
    @Column(name = "image_url", length = 300)
    private String imageUrl;

    /** Código único de invitación de 6 dígitos ({@code 000000}–{@code 999999}). */
    @Column(name = "invite_code", nullable = false, unique = true, length = 6)
    private String inviteCode;

    /** Usuario que creó el grupo (el único que nombra al copropietario). */
    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    /**
     * Copropietario del grupo (puede editarlo) o {@code null} si no hay. Nullable y de tipo
     * objeto para que {@code ddl-auto=update} pueda añadir la columna con filas antiguas.
     */
    @Column(name = "co_owner_id")
    private Long coOwnerId;

    @Column(name = "created_at", nullable = false)
    private long createdAt;

    @Column(name = "updated_at", nullable = false)
    private long updatedAt;

    @Column(nullable = false)
    private boolean deleted;

    /** Constructor vacío requerido por JPA. */
    protected ExpenseGroup() {
    }

    /**
     * Crea un grupo nuevo con marcas de tiempo del servidor y {@code deleted = false}.
     *
     * @param name       nombre ya validado y recortado.
     * @param type       tipo de grupo.
     * @param imageUrl   ruta relativa de la imagen o {@code null}.
     * @param inviteCode código único de 6 dígitos.
     * @param createdBy  id del creador.
     */
    public ExpenseGroup(String name, GroupType type, String imageUrl, String inviteCode, Long createdBy) {
        this.name = name;
        this.type = type;
        this.imageUrl = imageUrl;
        this.inviteCode = inviteCode;
        this.createdBy = createdBy;
        long now = System.currentTimeMillis();
        this.createdAt = now;
        this.updatedAt = now;
        this.deleted = false;
    }

    /**
     * Actualiza los campos editables del grupo (nunca {@code inviteCode} ni {@code createdBy})
     * y refresca {@code updatedAt}.
     *
     * @param name     nuevo nombre.
     * @param type     nuevo tipo.
     * @param imageUrl nueva ruta relativa de imagen o {@code null}.
     */
    public void update(String name, GroupType type, String imageUrl) {
        this.name = name;
        this.type = type;
        this.imageUrl = imageUrl;
        this.updatedAt = System.currentTimeMillis();
    }

    /**
     * Nombra, cambia o quita (con {@code null}) al copropietario y refresca {@code updatedAt}
     * para que la sincronización lleve el cambio a los demás móviles.
     *
     * @param userId id del nuevo copropietario o {@code null}.
     */
    public void setCoOwner(Long userId) {
        this.coOwnerId = userId;
        this.updatedAt = System.currentTimeMillis();
    }

    /** @return id generado por la base de datos. */
    public Long getId() {
        return id;
    }

    /** @return nombre visible del grupo. */
    public String getName() {
        return name;
    }

    /** @return tipo de grupo. */
    public GroupType getType() {
        return type;
    }

    /** @return ruta relativa de la imagen o {@code null}. */
    public String getImageUrl() {
        return imageUrl;
    }

    /** @return código único de invitación de 6 dígitos. */
    public String getInviteCode() {
        return inviteCode;
    }

    /** @return id del creador del grupo. */
    public Long getCreatedBy() {
        return createdBy;
    }

    /** @return id del copropietario o {@code null} si no hay. */
    public Long getCoOwnerId() {
        return coOwnerId;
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
