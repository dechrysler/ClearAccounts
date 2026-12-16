package es.upm.clearaccounts.backend.sync;

import java.util.List;

import es.upm.clearaccounts.backend.category.CategoryDto;
import es.upm.clearaccounts.backend.expense.ExpenseDto;
import es.upm.clearaccounts.backend.group.GroupDto;
import es.upm.clearaccounts.backend.group.GroupMemberDto;
import es.upm.clearaccounts.backend.settlement.SettlementDto;
import es.upm.clearaccounts.backend.user.UserDto;

/**
 * Respuesta de {@code GET /api/sync?since={ms}} (docs/modelo-datos-y-api.md §5.1).
 *
 * @param serverTime  reloj del servidor antes de consultar; la app lo guarda como
 *                    {@code since} de la siguiente sincronización.
 * @param users       el usuario del token y los miembros de sus grupos.
 * @param categories  todas las categorías.
 * @param groups      grupos visibles para el usuario.
 * @param members     pertenencias de esos grupos.
 * @param expenses    gastos personales del usuario y gastos de sus grupos.
 * @param settlements liquidaciones de sus grupos.
 */
public record SyncResponse(
        long serverTime,
        List<UserDto> users,
        List<CategoryDto> categories,
        List<GroupDto> groups,
        List<GroupMemberDto> members,
        List<ExpenseDto> expenses,
        List<SettlementDto> settlements) {

}
