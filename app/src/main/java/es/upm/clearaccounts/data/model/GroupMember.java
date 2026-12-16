package es.upm.clearaccounts.data.model;

import com.google.gson.annotations.SerializedName;

/**
 * Relacion de un usuario con un grupo, incluyendo fecha de entrada y ultima modificacion.
 */
public final class GroupMember {

    @SerializedName("groupId")
    private final long groupId;

    @SerializedName("userId")
    private final long userId;

    @SerializedName("joinedAt")
    private final long joinedAt;

    @SerializedName("updatedAt")
    private final long updatedAt;

    /**
     * Crea una instancia de miembro de grupo.
     *
     * @param groupId identificador del grupo
     * @param userId identificador del usuario miembro
     * @param joinedAt momento en que se unió en milisegundos UTC
     * @param updatedAt última modificación en milisegundos UTC
     */
    public GroupMember(long groupId, long userId, long joinedAt, long updatedAt) {
        this.groupId = groupId;
        this.userId = userId;
        this.joinedAt = joinedAt;
        this.updatedAt = updatedAt;
    }

    /** Devuelve el identificador del grupo. */
    public long getGroupId() {
        return groupId;
    }

    /** Devuelve el identificador del usuario miembro. */
    public long getUserId() {
        return userId;
    }

    /** Devuelve la fecha en la que el usuario se unió al grupo en milisegundos UTC. */
    public long getJoinedAt() {
        return joinedAt;
    }

    /** Devuelve la última modificación en milisegundos UTC. */
    public long getUpdatedAt() {
        return updatedAt;
    }
}
