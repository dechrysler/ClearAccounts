package es.upm.clearaccounts.backend.group;

import org.springframework.stereotype.Component;

import es.upm.clearaccounts.backend.expense.GroupMembershipChecker;

/**
 * Implementación real de {@link GroupMembershipChecker} sobre {@code expense_groups} y
 * {@code group_members}. Sustituye al comprobador provisional de {@code B04} para habilitar
 * los gastos compartidos contra PostgreSQL.
 */
@Component
public class JpaGroupMembershipChecker implements GroupMembershipChecker {

    private final ExpenseGroupRepository expenseGroupRepository;
    private final GroupMemberRepository groupMemberRepository;

    public JpaGroupMembershipChecker(ExpenseGroupRepository expenseGroupRepository,
            GroupMemberRepository groupMemberRepository) {
        this.expenseGroupRepository = expenseGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
    }

    @Override
    public boolean isMember(Long groupId, Long userId) {
        return expenseGroupRepository.existsByIdAndDeletedFalse(groupId)
                && groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, userId);
    }

}
