package es.upm.clearaccounts.backend.group;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code group_members}.
 */
public interface GroupMemberRepository extends JpaRepository<GroupMember, GroupMemberId> {

    /**
     * Comprueba si el usuario pertenece al grupo indicado.
     *
     * @param groupId id del grupo.
     * @param userId  id del usuario.
     * @return {@code true} si existe la fila en {@code group_members}.
     */
    boolean existsByIdGroupIdAndIdUserId(Long groupId, Long userId);

}
