package es.upm.clearaccounts.backend.expense;

/**
 * Comprueba si un usuario pertenece a un grupo activo.
 *
 * <p>Se define como interfaz para desacoplar {@code B04} (gastos) de {@code B05} (grupos):
 * cuando se implemente {@code B05}, bastará con conectar esta interfaz a
 * {@code group_members} sin tocar {@link ExpenseService}.</p>
 */
public interface GroupMembershipChecker {

    /**
     * Indica si {@code userId} es miembro del grupo {@code groupId}.
     *
     * @param groupId id del grupo.
     * @param userId  id del usuario.
     * @return {@code true} si el grupo existe, está activo y el usuario es miembro.
     */
    boolean isMember(Long groupId, Long userId);

}
