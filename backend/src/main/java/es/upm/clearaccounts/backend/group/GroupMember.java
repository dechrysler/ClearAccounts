package es.upm.clearaccounts.backend.group;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Pertenencia de un usuario a un grupo: tabla {@code group_members}
 * (docs/modelo-datos-y-api.md §2).
 */
@Entity
@Table(name = "group_members")
public class GroupMember {

    @EmbeddedId
    private GroupMemberId id;

    @Column(name = "joined_at", nullable = false)
    private long joinedAt;

    @Column(name = "updated_at", nullable = false)
    private long updatedAt;

    /** Constructor vacío requerido por JPA. */
    protected GroupMember() {
    }

    /**
     * Registra la entrada de un usuario en un grupo con la hora actual del servidor.
     *
     * @param groupId id del grupo.
     * @param userId  id del usuario.
     */
    public GroupMember(Long groupId, Long userId) {
        this.id = new GroupMemberId(groupId, userId);
        long now = System.currentTimeMillis();
        this.joinedAt = now;
        this.updatedAt = now;
    }

    /** @return clave compuesta {@code (groupId, userId)}. */
    public GroupMemberId getId() {
        return id;
    }

    /** @return milisegundos de entrada al grupo. */
    public long getJoinedAt() {
        return joinedAt;
    }

    /** @return milisegundos de última modificación. */
    public long getUpdatedAt() {
        return updatedAt;
    }

}
