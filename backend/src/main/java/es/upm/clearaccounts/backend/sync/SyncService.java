package es.upm.clearaccounts.backend.sync;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.category.CategoryDto;
import es.upm.clearaccounts.backend.category.CategoryRepository;
import es.upm.clearaccounts.backend.expense.Expense;
import es.upm.clearaccounts.backend.expense.ExpenseDto;
import es.upm.clearaccounts.backend.expense.ExpenseRepository;
import es.upm.clearaccounts.backend.expense.ExpenseSplit;
import es.upm.clearaccounts.backend.expense.ExpenseSplitRepository;
import es.upm.clearaccounts.backend.group.ExpenseGroupRepository;
import es.upm.clearaccounts.backend.group.GroupDto;
import es.upm.clearaccounts.backend.group.GroupMember;
import es.upm.clearaccounts.backend.group.GroupMemberDto;
import es.upm.clearaccounts.backend.group.GroupMemberRepository;
import es.upm.clearaccounts.backend.settlement.SettlementDto;
import es.upm.clearaccounts.backend.settlement.SettlementRepository;
import es.upm.clearaccounts.backend.user.UserDto;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Sincronización incremental de {@code GET /api/sync?since={ms}}
 * (docs/modelo-datos-y-api.md §5.1).
 *
 * <p>Devuelve solo lo visible para el usuario del token con {@code updatedAt >= since},
 * incluidos los borrados lógicos. Si el usuario entró en un grupo después de {@code since}
 * ({@code joinedAt >= since}), ese grupo se trata como si {@code since} fuera 0 y se
 * devuelve todo su contenido, para que el móvil lo tenga completo.</p>
 */
@Service
public class SyncService {

    private final ExpenseGroupRepository expenseGroupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final SettlementRepository settlementRepository;

    public SyncService(ExpenseGroupRepository expenseGroupRepository,
            GroupMemberRepository groupMemberRepository,
            UserRepository userRepository,
            CategoryRepository categoryRepository,
            ExpenseRepository expenseRepository,
            ExpenseSplitRepository expenseSplitRepository,
            SettlementRepository settlementRepository) {
        this.expenseGroupRepository = expenseGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.settlementRepository = settlementRepository;
    }

    /**
     * Calcula la respuesta de sincronización para el usuario autenticado.
     *
     * <p>El {@code serverTime} se toma <b>antes</b> de consultar la base de datos: así
     * ningún cambio posterior a esas consultas se pierde en la próxima sincronización.</p>
     *
     * @param currentUserId id del usuario del JWT.
     * @param since         última marca de tiempo conocida por la app (0 = todo).
     * @return los datos visibles modificados desde {@code since}.
     */
    @Transactional(readOnly = true)
    public SyncResponse sync(long currentUserId, long since) {
        long now = System.currentTimeMillis();

        List<GroupMember> myMemberships = groupMemberRepository.findByIdUserId(currentUserId);
        Set<Long> myGroupIds = myMemberships.stream()
                .map(m -> m.getId().getGroupId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        // Grupos en los que entré a partir de since: hay que devolverlos completos.
        Set<Long> fullGroupIds = myMemberships.stream()
                .filter(m -> m.getJoinedAt() >= since)
                .map(m -> m.getId().getGroupId())
                .collect(Collectors.toSet());

        List<GroupDto> groups = myGroupIds.isEmpty()
                ? List.of()
                : expenseGroupRepository.findByIdIn(myGroupIds).stream()
                        .filter(g -> fullGroupIds.contains(g.getId()) || g.getUpdatedAt() >= since)
                        .map(GroupDto::from)
                        .toList();

        List<GroupMember> groupMembers = myGroupIds.isEmpty()
                ? List.of()
                : groupMemberRepository.findByIdGroupIdIn(myGroupIds);
        List<GroupMemberDto> members = groupMembers.stream()
                .filter(m -> fullGroupIds.contains(m.getId().getGroupId())
                        || m.getUpdatedAt() >= since)
                .map(GroupMemberDto::from)
                .toList();

        // Los usuarios son pocos y la app los necesita para mostrar nombres: se devuelven
        // siempre el usuario del token y todos los miembros de sus grupos.
        Set<Long> visibleUserIds = new LinkedHashSet<>();
        visibleUserIds.add(currentUserId);
        groupMembers.forEach(m -> visibleUserIds.add(m.getId().getUserId()));
        List<UserDto> users = userRepository.findByIdIn(visibleUserIds).stream()
                .map(UserDto::from)
                .toList();

        List<CategoryDto> categories = categoryRepository.findAllByOrderBySortOrderAsc().stream()
                .map(CategoryDto::from)
                .toList();

        List<Expense> visibleExpenses = new ArrayList<>();
        expenseRepository.findByGroupIdIsNullAndCreatedBy(currentUserId).stream()
                .filter(e -> e.getUpdatedAt() >= since)
                .forEach(visibleExpenses::add);
        if (!myGroupIds.isEmpty()) {
            expenseRepository.findByGroupIdIn(myGroupIds).stream()
                    .filter(e -> fullGroupIds.contains(e.getGroupId()) || e.getUpdatedAt() >= since)
                    .forEach(visibleExpenses::add);
        }
        List<ExpenseDto> expenses = toExpenseDtos(visibleExpenses);

        List<SettlementDto> settlements = myGroupIds.isEmpty()
                ? List.of()
                : settlementRepository.findByGroupIdIn(myGroupIds).stream()
                        .filter(s -> fullGroupIds.contains(s.getGroupId()) || s.getUpdatedAt() >= since)
                        .map(SettlementDto::from)
                        .toList();

        return new SyncResponse(now, users, categories, groups, members, expenses, settlements);
    }

    private List<ExpenseDto> toExpenseDtos(List<Expense> expenses) {
        List<Long> sharedIds = expenses.stream()
                .filter(e -> e.getGroupId() != null && e.getId() != null)
                .map(Expense::getId)
                .toList();
        Map<Long, List<ExpenseSplit>> splitsByExpense = sharedIds.isEmpty()
                ? Map.of()
                : expenseSplitRepository.findByIdExpenseIdIn(sharedIds).stream()
                        .collect(Collectors.groupingBy(s -> s.getId().getExpenseId()));
        splitsByExpense.values().forEach(splits -> splits.sort(
                Comparator.comparing(s -> s.getId().getUserId())));

        return expenses.stream()
                .map(e -> ExpenseDto.from(e, e.getGroupId() == null
                        ? null
                        : splitsByExpense.getOrDefault(e.getId(), List.of())))
                .toList();
    }

}
