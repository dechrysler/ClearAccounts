package es.upm.clearaccounts.data.model;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Grupo en el que varios usuarios registran y reparten gastos compartidos.
 */
public final class Group {

    @SerializedName("id")
    private final long id;

    @SerializedName("name")
    private final String name;

    @SerializedName("type")
    private final GroupType type;

    @SerializedName("imageUrl")
    @Nullable
    private final String imageUrl;

    @SerializedName("inviteCode")
    private final String inviteCode;

    @SerializedName("createdBy")
    private final long createdBy;

    /** Id del copropietario (puede editar el grupo) o null si el grupo no tiene. */
    @SerializedName("coOwnerId")
    @Nullable
    private final Long coOwnerId;

    @SerializedName("createdAt")
    private final long createdAt;

    @SerializedName("updatedAt")
    private final long updatedAt;

    @SerializedName("deleted")
    private final boolean deleted;

    /**
     * Crea una instancia de grupo.
     *
     * @param id identificador del grupo en el servidor
     * @param name nombre del grupo
     * @param type tipo de grupo
     * @param imageUrl ruta relativa de la imagen del grupo o null
     * @param inviteCode código único de 6 dígitos para invitar a otros miembros
     * @param createdBy id del usuario que creó el grupo
     * @param coOwnerId id del copropietario del grupo o null si no tiene
     * @param createdAt fecha de creación en milisegundos UTC
     * @param updatedAt última modificación en milisegundos UTC
     * @param deleted indica si el grupo fue borrado lógicamente en el servidor
     */
    public Group(long id, String name, GroupType type, @Nullable String imageUrl,
            String inviteCode, long createdBy, @Nullable Long coOwnerId, long createdAt,
            long updatedAt, boolean deleted) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.imageUrl = imageUrl;
        this.inviteCode = inviteCode;
        this.createdBy = createdBy;
        this.coOwnerId = coOwnerId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deleted = deleted;
    }

    /** Devuelve el identificador del grupo. */
    public long getId() {
        return id;
    }

    /** Devuelve el nombre del grupo. */
    public String getName() {
        return name;
    }

    /** Devuelve el tipo de grupo. */
    public GroupType getType() {
        return type;
    }

    /** Devuelve la ruta relativa de la imagen del grupo o null. */
    @Nullable
    public String getImageUrl() {
        return imageUrl;
    }

    /** Devuelve el código de invitación de 6 dígitos. */
    public String getInviteCode() {
        return inviteCode;
    }

    /** Devuelve el id del usuario creador del grupo. */
    public long getCreatedBy() {
        return createdBy;
    }

    /** Devuelve el id del copropietario del grupo o null si no tiene. */
    @Nullable
    public Long getCoOwnerId() {
        return coOwnerId;
    }

    /** Devuelve la fecha de creación en milisegundos UTC. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** Devuelve la fecha de última modificación en milisegundos UTC. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** Indica si el grupo ha sido marcado como borrado en el servidor. */
    public boolean isDeleted() {
        return deleted;
    }
}
