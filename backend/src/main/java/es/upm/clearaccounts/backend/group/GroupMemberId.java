package es.upm.clearaccounts.backend.group;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Clave primaria compuesta {@code (group_id, user_id)} de {@link GroupMember}.
 */
@Embeddable
public class GroupMemberId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "group_id", nullable = false)
    private Long groupId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Constructor vacío requerido por JPA. */
    protected GroupMemberId() {
    }

    /**
     * Crea la clave compuesta para la pertenencia de un usuario a un grupo.
     *
     * @param groupId id del grupo.
     * @param userId  id del miembro.
     */
    public GroupMemberId(Long groupId, Long userId) {
        this.groupId = groupId;
        this.userId = userId;
    }

    /** @return id del grupo. */
    public Long getGroupId() {
        return groupId;
    }

    /** @return id del usuario miembro. */
    public Long getUserId() {
        return userId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof GroupMemberId other)) {
            return false;
        }
        return Objects.equals(groupId, other.groupId) && Objects.equals(userId, other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(groupId, userId);
    }

}
