package es.upm.clearaccounts.backend.expense;

import org.springframework.stereotype.Component;

/**
 * Implementación provisional de {@link GroupMembershipChecker} mientras no exista
 * {@code B05} (tabla {@code group_members}).
 *
 * <p>Devuelve siempre {@code false} porque todavía no existen grupos en el servidor;
 * en {@code B05} se sustituirá por la consulta real al repositorio de miembros.</p>
 */
@Component
public class NoOpGroupMembershipChecker implements GroupMembershipChecker {

    @Override
    public boolean isMember(Long groupId, Long userId) {
        return false;
    }

}
