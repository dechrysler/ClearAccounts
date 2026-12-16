package es.upm.clearaccounts.backend.group;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Acceso a la tabla {@code expense_groups}.
 */
public interface ExpenseGroupRepository extends JpaRepository<ExpenseGroup, Long> {

    /**
     * Busca un grupo activo por su id.
     *
     * @param id id del grupo.
     * @return el grupo si existe y {@code deleted == false}.
     */
    Optional<ExpenseGroup> findByIdAndDeletedFalse(Long id);

    /**
     * Busca un grupo activo por su código de invitación de 6 dígitos.
     *
     * @param inviteCode código de 6 dígitos.
     * @return el grupo si existe y {@code deleted == false}.
     */
    Optional<ExpenseGroup> findByInviteCodeAndDeletedFalse(String inviteCode);

    /**
     * Comprueba si ya existe algún grupo con ese código de invitación.
     *
     * @param inviteCode código de 6 dígitos.
     * @return {@code true} si ya está en uso.
     */
    boolean existsByInviteCode(String inviteCode);

    /**
     * Comprueba si existe un grupo activo con ese id.
     *
     * @param id id del grupo.
     * @return {@code true} si existe y no está borrado.
     */
    boolean existsByIdAndDeletedFalse(Long id);

    /**
     * Devuelve los grupos con los ids indicados (incluidos los borrados lógicamente, para
     * que la sincronización pueda propagar el borrado).
     *
     * @param ids ids de los grupos.
     * @return los grupos encontrados.
     */
    List<ExpenseGroup> findByIdIn(Collection<Long> ids);

}
