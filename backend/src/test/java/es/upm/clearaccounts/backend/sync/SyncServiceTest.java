package es.upm.clearaccounts.backend.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.category.Category;
import es.upm.clearaccounts.backend.category.CategoryRepository;
import es.upm.clearaccounts.backend.expense.Expense;
import es.upm.clearaccounts.backend.expense.ExpenseRepository;
import es.upm.clearaccounts.backend.expense.ExpenseSplit;
import es.upm.clearaccounts.backend.expense.ExpenseSplitRepository;
import es.upm.clearaccounts.backend.expense.PaymentMethod;
import es.upm.clearaccounts.backend.expense.SplitType;
import es.upm.clearaccounts.backend.group.ExpenseGroup;
import es.upm.clearaccounts.backend.group.ExpenseGroupRepository;
import es.upm.clearaccounts.backend.group.GroupMember;
import es.upm.clearaccounts.backend.group.GroupMemberRepository;
import es.upm.clearaccounts.backend.group.GroupType;
import es.upm.clearaccounts.backend.settlement.Settlement;
import es.upm.clearaccounts.backend.settlement.SettlementRepository;
import es.upm.clearaccounts.backend.user.User;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Tests unitarios de {@link SyncService}: visibilidad, filtro por {@code since}, borrados
 * lógicos y contenido completo de los grupos a los que el usuario se acaba de unir.
 */
class SyncServiceTest {

    private static final LocalDate TODAY = LocalDate.now();

    private ExpenseGroupRepository groupRepository;
    private GroupMemberRepository memberRepository;
    private UserRepository userRepository;
    private CategoryRepository categoryRepository;
    private ExpenseRepository expenseRepository;
    private ExpenseSplitRepository splitRepository;
    private SettlementRepository settlementRepository;
    private SyncService service;

    private User user7;
    private User user9;

    @BeforeEach
    void setUp() {
        groupRepository = mock(ExpenseGroupRepository.class);
        memberRepository = mock(GroupMemberRepository.class);
        userRepository = mock(UserRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        expenseRepository = mock(ExpenseRepository.class);
        splitRepository = mock(ExpenseSplitRepository.class);
        settlementRepository = mock(SettlementRepository.class);
        service = new SyncService(groupRepository, memberRepository, userRepository,
                categoryRepository, expenseRepository, splitRepository, settlementRepository);

        user7 = new User("Ana", "ana@example.com", "hash");
        ReflectionTestUtils.setField(user7, "id", 7L);
        user9 = new User("Luis", "luis@example.com", "hash");
        ReflectionTestUtils.setField(user9, "id", 9L);

        when(categoryRepository.findAllByOrderBySortOrderAsc())
                .thenReturn(List.of(new Category("Alimentación", "images/categories/food.png", "#2A9D8F", 1)));
        when(userRepository.findByIdIn(anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            List<User> result = new ArrayList<>();
            if (ids.contains(7L)) {
                result.add(user7);
            }
            if (ids.contains(9L)) {
                result.add(user9);
            }
            return result;
        });
        when(splitRepository.findByIdExpenseIdIn(anyCollection())).thenReturn(List.of());
    }

    /** Solo se ve lo propio y lo de los grupos a los que pertenezco; nunca lo ajeno. */
    @Test
    void syncFromZeroReturnsOnlyVisibleData() {
        GroupMember myMembership = member(3L, 7L, 100L, 100L);
        GroupMember otherMember = member(3L, 9L, 100L, 100L);
        ExpenseGroup myGroup = group(3L, 7L, 100L, false);
        Expense personal = expense(41L, null, 7L, 100L, false);
        Expense shared = expense(42L, 3L, 7L, 100L, false);
        ExpenseSplit split7 = split(42L, 7L, 500L);
        ExpenseSplit split9 = split(42L, 9L, 500L);

        when(memberRepository.findByIdUserId(7L)).thenReturn(List.of(myMembership));
        when(memberRepository.findByIdGroupIdIn(anyCollection())).thenReturn(List.of(myMembership, otherMember));
        when(groupRepository.findByIdIn(anyCollection())).thenReturn(List.of(myGroup));
        when(expenseRepository.findByGroupIdIsNullAndCreatedBy(7L)).thenReturn(List.of(personal));
        when(expenseRepository.findByGroupIdIn(anyCollection())).thenReturn(List.of(shared));
        when(splitRepository.findByIdExpenseIdIn(List.of(42L))).thenReturn(List.of(split9, split7));
        when(settlementRepository.findByGroupIdIn(anyCollection())).thenReturn(List.of());

        SyncResponse response = service.sync(7L, 0L);

        assertThat(response.serverTime()).isPositive();
        assertThat(response.groups()).extracting(g -> g.id()).containsExactly(3L);
        assertThat(response.members()).extracting(m -> m.groupId() + ":" + m.userId())
                .containsExactlyInAnyOrder("3:7", "3:9");
        assertThat(response.users()).extracting(u -> u.id()).containsExactlyInAnyOrder(7L, 9L);
        assertThat(response.categories()).hasSize(1);
        assertThat(response.expenses()).extracting(e -> e.id()).containsExactlyInAnyOrder(41L, 42L);
        assertThat(response.expenses().stream().filter(e -> e.id().equals(41L)).findFirst().orElseThrow().splits())
                .isNull();
        assertThat(response.expenses().stream().filter(e -> e.id().equals(42L)).findFirst().orElseThrow().splits())
                .extracting(s -> s.userId()).containsExactly(7L, 9L);
    }

    /** Filtra por {@code updatedAt >= since}, incluye borrados y completa los grupos recién unidos. */
    @Test
    void syncFiltersBySinceAndReturnsNewlyJoinedGroupCompletely() {
        long since = 100L;
        // Grupo 3: entré antes de since, así que solo llegan sus cambios posteriores.
        // Grupo 4: entré después de since (joinedAt >= since), así que llega todo.
        GroupMember membership3 = member(3L, 7L, 50L, 50L);
        GroupMember membership4 = member(4L, 7L, 150L, 150L);
        when(memberRepository.findByIdUserId(7L)).thenReturn(List.of(membership3, membership4));
        when(memberRepository.findByIdGroupIdIn(anyCollection())).thenReturn(List.of(
                membership3,
                member(3L, 9L, 50L, 120L),
                membership4,
                member(4L, 9L, 50L, 50L)));
        when(groupRepository.findByIdIn(anyCollection())).thenReturn(List.of(
                group(3L, 7L, 50L, false),
                group(4L, 7L, 50L, false)));

        Expense personalOld = expense(41L, null, 7L, 50L, false);
        Expense personalNew = expense(42L, null, 7L, 120L, false);
        Expense personalDeleted = expense(43L, null, 7L, 200L, true);
        Expense group3Old = expense(44L, 3L, 7L, 50L, false);
        Expense group3Deleted = expense(45L, 3L, 7L, 200L, true);
        Expense group4Old = expense(46L, 4L, 9L, 50L, false);
        when(expenseRepository.findByGroupIdIsNullAndCreatedBy(7L))
                .thenReturn(List.of(personalOld, personalNew, personalDeleted));
        when(expenseRepository.findByGroupIdIn(anyCollection()))
                .thenReturn(List.of(group3Old, group3Deleted, group4Old));
        when(splitRepository.findByIdExpenseIdIn(anyCollection())).thenReturn(List.of(
                split(45L, 7L, 1000L), split(45L, 9L, 500L), split(46L, 9L, 1000L)));
        Settlement settlementGroup3Old = settlement(51L, 3L, 7L, 50L, false);
        Settlement settlementGroup3Deleted = settlement(52L, 3L, 7L, 200L, true);
        Settlement settlementGroup4Old = settlement(53L, 4L, 7L, 50L, false);
        when(settlementRepository.findByGroupIdIn(anyCollection())).thenReturn(List.of(
                settlementGroup3Old, settlementGroup3Deleted, settlementGroup4Old));

        SyncResponse response = service.sync(7L, since);

        assertThat(response.groups()).extracting(g -> g.id()).containsExactly(4L);
        assertThat(response.members()).extracting(m -> m.groupId() + ":" + m.userId())
                .containsExactlyInAnyOrder("3:9", "4:7", "4:9");
        assertThat(response.expenses()).extracting(e -> e.id())
                .containsExactlyInAnyOrder(42L, 43L, 45L, 46L);
        assertThat(response.expenses().stream().filter(e -> e.id().equals(43L)).findFirst().orElseThrow().deleted())
                .isTrue();
        assertThat(response.expenses().stream().filter(e -> e.id().equals(45L)).findFirst().orElseThrow().deleted())
                .isTrue();
        assertThat(response.expenses().stream().filter(e -> e.id().equals(46L)).findFirst().orElseThrow().splits())
                .hasSize(1);
        assertThat(response.settlements()).extracting(s -> s.id()).containsExactlyInAnyOrder(52L, 53L);
        assertThat(response.settlements().stream().filter(s -> s.id().equals(52L)).findFirst().orElseThrow().deleted())
                .isTrue();
    }

    /** {@code coOwnerId} viaja en los grupos de la sincronización (y es {@code null} si no hay). */
    @Test
    void syncReturnsCoOwnerIdOfGroups() {
        GroupMember myMembership = member(3L, 7L, 100L, 100L);
        ExpenseGroup withCoOwner = group(3L, 9L, 100L, false);
        withCoOwner.setCoOwner(7L);
        ExpenseGroup withoutCoOwner = group(4L, 9L, 100L, false);
        when(memberRepository.findByIdUserId(7L)).thenReturn(List.of(myMembership, member(4L, 7L, 100L, 100L)));
        when(memberRepository.findByIdGroupIdIn(anyCollection())).thenReturn(List.of(myMembership));
        when(groupRepository.findByIdIn(anyCollection())).thenReturn(List.of(withCoOwner, withoutCoOwner));
        when(expenseRepository.findByGroupIdIsNullAndCreatedBy(7L)).thenReturn(List.of());
        when(expenseRepository.findByGroupIdIn(anyCollection())).thenReturn(List.of());
        when(settlementRepository.findByGroupIdIn(anyCollection())).thenReturn(List.of());

        SyncResponse response = service.sync(7L, 0L);

        assertThat(response.groups()).extracting(g -> g.id() + ":" + g.coOwnerId())
                .containsExactlyInAnyOrder("3:7", "4:null");
    }

    private static GroupMember member(Long groupId, Long userId, long joinedAt, long updatedAt) {
        GroupMember member = new GroupMember(groupId, userId);
        ReflectionTestUtils.setField(member, "joinedAt", joinedAt);
        ReflectionTestUtils.setField(member, "updatedAt", updatedAt);
        return member;
    }

    private static ExpenseGroup group(Long id, Long createdBy, long updatedAt, boolean deleted) {
        ExpenseGroup group = new ExpenseGroup("Grupo " + id, GroupType.TRIP, null, "48291" + id, createdBy);
        ReflectionTestUtils.setField(group, "id", id);
        ReflectionTestUtils.setField(group, "updatedAt", updatedAt);
        ReflectionTestUtils.setField(group, "deleted", deleted);
        return group;
    }

    private static Expense expense(Long id, Long groupId, Long createdBy, long updatedAt, boolean deleted) {
        Expense expense = new Expense(groupId, createdBy, createdBy, 1L, "Gasto " + id, null, 1000L,
                TODAY, PaymentMethod.CARD, null, groupId == null ? null : SplitType.EQUAL);
        ReflectionTestUtils.setField(expense, "id", id);
        ReflectionTestUtils.setField(expense, "updatedAt", updatedAt);
        ReflectionTestUtils.setField(expense, "deleted", deleted);
        return expense;
    }

    private static ExpenseSplit split(Long expenseId, Long userId, long amountCents) {
        return new ExpenseSplit(expenseId, userId, amountCents, null);
    }

    private static Settlement settlement(Long id, Long groupId, Long createdBy, long updatedAt, boolean deleted) {
        Settlement settlement = new Settlement(groupId, 9L, 7L, 3000L, TODAY, null, createdBy);
        ReflectionTestUtils.setField(settlement, "id", id);
        ReflectionTestUtils.setField(settlement, "updatedAt", updatedAt);
        ReflectionTestUtils.setField(settlement, "deleted", deleted);
        return settlement;
    }

}
