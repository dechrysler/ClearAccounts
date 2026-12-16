package es.upm.clearaccounts.backend.group;

import java.util.Collection;
import java.util.List;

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

    /**
     * Devuelve todas las pertenencias del usuario (para saber a qué grupos pertenece).
     *
     * @param userId id del usuario.
     * @return sus filas de {@code group_members}.
     */
    List<GroupMember> findByIdUserId(Long userId);

    /**
     * Devuelve todos los miembros de los grupos indicados.
     *
     * @param groupIds ids de los grupos.
     * @return filas de {@code group_members} de esos grupos.
     */
    List<GroupMember> findByIdGroupIdIn(Collection<Long> groupIds);

}
