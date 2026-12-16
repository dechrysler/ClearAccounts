package es.upm.clearaccounts.backend.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.category.CategoryRepository;
import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Tests unitarios de {@link ExpenseService}: gastos personales, gastos compartidos,
 * validación de repartos, permisos y borrado lógico.
 */
class ExpenseServiceTest {

    private static final LocalDate TODAY = LocalDate.now();

    private ExpenseRepository expenseRepository;
    private ExpenseSplitRepository expenseSplitRepository;
    private CategoryRepository categoryRepository;
    private GroupMembershipChecker membershipChecker;
    private ExpenseService service;

    @BeforeEach
    void setUp() {
        expenseRepository = mock(ExpenseRepository.class);
        expenseSplitRepository = mock(ExpenseSplitRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        membershipChecker = mock(GroupMembershipChecker.class);
        service = new ExpenseService(expenseRepository, expenseSplitRepository, categoryRepository, membershipChecker);

        when(categoryRepository.existsById(1L)).thenReturn(true);
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            if (e.getId() == null) {
                ReflectionTestUtils.setField(e, "id", 41L);
            }
            return e;
        });
        when(expenseSplitRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
    }

    /** En un gasto personal el servidor ignora {@code payerId}, normaliza textos y devuelve {@code splits = null}. */
    @Test
    void createPersonalExpenseSetsPayerToCurrentUserAndNullSplits() {
        ExpenseRequest request = new ExpenseRequest(null, 999L, 1L, "  Café  ", "   ", 250L,
                TODAY, PaymentMethod.CARD, "images/abc.jpg", null, null);

        ExpenseDto dto = service.create(7L, request);

        assertThat(dto.id()).isEqualTo(41L);
        assertThat(dto.groupId()).isNull();
        assertThat(dto.createdBy()).isEqualTo(7L);
        assertThat(dto.payerId()).isEqualTo(7L);
        assertThat(dto.concept()).isEqualTo("Café");
        assertThat(dto.description()).isNull();
        assertThat(dto.receiptUrl()).isEqualTo("images/abc.jpg");
        assertThat(dto.splitType()).isNull();
        assertThat(dto.splits()).isNull();
        assertThat(dto.deleted()).isFalse();
    }

    /** Categoría inexistente devuelve 400 {@code VALIDATION_ERROR}. */
    @Test
    void createWithUnknownCategoryFails() {
        ExpenseRequest request = new ExpenseRequest(null, null, 99L, "Café", null, 250L,
                TODAY, PaymentMethod.CARD, null, null, null);

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Un {@code receiptUrl} que no empieza por {@code images/} devuelve 400 {@code VALIDATION_ERROR}. */
    @Test
    void createWithAbsoluteReceiptUrlFails() {
        ExpenseRequest request = new ExpenseRequest(null, null, 1L, "Café", null, 250L,
                TODAY, PaymentMethod.CARD, "http://ejemplo.com/foto.jpg", null, null);

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Un gasto personal no puede llevar {@code splitType}. */
    @Test
    void createPersonalExpenseWithSplitTypeFails() {
        ExpenseRequest request = new ExpenseRequest(null, null, 1L, "Café", null, 250L,
                TODAY, PaymentMethod.CARD, null, SplitType.EQUAL, null);

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Gasto compartido {@code EQUAL} válido: guarda los splits ordenados por {@code userId}. */
    @Test
    void createSharedEqualExpenseSucceedsAndSortsSplits() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 9L)).thenReturn(true);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.EQUAL,
                List.of(
                        new ExpenseSplitDto(9L, 500L, null),
                        new ExpenseSplitDto(7L, 500L, null)));

        ExpenseDto dto = service.create(7L, request);

        assertThat(dto.groupId()).isEqualTo(3L);
        assertThat(dto.splitType()).isEqualTo(SplitType.EQUAL);
        assertThat(dto.splits()).hasSize(2);
        assertThat(dto.splits().get(0).userId()).isEqualTo(7L);
        assertThat(dto.splits().get(1).userId()).isEqualTo(9L);
    }

    /** Gasto compartido {@code PERCENT} válido con suma de puntos básicos = 10000. */
    @Test
    void createSharedPercentExpenseSucceeds() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 9L)).thenReturn(true);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Hotel", null, 1000L,
                TODAY, PaymentMethod.TRANSFER, null, SplitType.PERCENT,
                List.of(
                        new ExpenseSplitDto(7L, 600L, 6000),
                        new ExpenseSplitDto(9L, 400L, 4000)));

        ExpenseDto dto = service.create(7L, request);

        assertThat(dto.splits().get(0).percentBp()).isEqualTo(6000);
        assertThat(dto.splits().get(1).percentBp()).isEqualTo(4000);
    }

    /** Si quien crea el gasto compartido no es miembro del grupo: 403 {@code NOT_MEMBER}. */
    @Test
    void createSharedExpenseWhenNotMemberReturnsForbidden() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(false);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.EQUAL,
                List.of(new ExpenseSplitDto(7L, 1000L, null)));

        assertApiError(() -> service.create(7L, request), HttpStatus.FORBIDDEN, "NOT_MEMBER");
    }

    /** Si las partes no suman el importe total: 400 {@code SPLIT_MISMATCH}. */
    @Test
    void createSharedExpenseWithMismatchedSumReturnsSplitMismatch() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 9L)).thenReturn(true);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.EXACT,
                List.of(
                        new ExpenseSplitDto(7L, 400L, null),
                        new ExpenseSplitDto(9L, 500L, null)));

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH");
    }

    /** En {@code PERCENT}, si los puntos básicos no suman 10000: 400 {@code SPLIT_MISMATCH}. */
    @Test
    void createSharedPercentExpenseWithWrongPercentSumReturnsSplitMismatch() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 9L)).thenReturn(true);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.PERCENT,
                List.of(
                        new ExpenseSplitDto(7L, 500L, 5000),
                        new ExpenseSplitDto(9L, 500L, 4000)));

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH");
    }

    /** Un participante que no pertenece al grupo provoca 400 {@code SPLIT_MISMATCH}. */
    @Test
    void createSharedExpenseWithNonMemberParticipantReturnsSplitMismatch() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 99L)).thenReturn(false);

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.EQUAL,
                List.of(
                        new ExpenseSplitDto(7L, 500L, null),
                        new ExpenseSplitDto(99L, 500L, null)));

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "SPLIT_MISMATCH");
    }

    /** Solo el creador puede editar un gasto: otro usuario recibe 403 {@code NOT_CREATOR}. */
    @Test
    void updateByNonCreatorReturnsForbidden() {
        Expense existing = new Expense(null, 7L, 7L, 1L, "Café", null, 200L,
                TODAY, PaymentMethod.CASH, null, null);
        ReflectionTestUtils.setField(existing, "id", 41L);
        when(expenseRepository.findByIdAndDeletedFalse(41L)).thenReturn(Optional.of(existing));

        ExpenseRequest request = new ExpenseRequest(null, null, 1L, "Café doble", null, 300L,
                TODAY, PaymentMethod.CASH, null, null, null);

        assertApiError(() -> service.update(9L, 41L, request), HttpStatus.FORBIDDEN, "NOT_CREATOR");
    }

    /** Al editar no se puede cambiar {@code groupId}. */
    @Test
    void updateChangingGroupIdReturnsValidationError() {
        Expense existing = new Expense(null, 7L, 7L, 1L, "Café", null, 200L,
                TODAY, PaymentMethod.CASH, null, null);
        ReflectionTestUtils.setField(existing, "id", 41L);
        when(expenseRepository.findByIdAndDeletedFalse(41L)).thenReturn(Optional.of(existing));

        ExpenseRequest request = new ExpenseRequest(3L, 7L, 1L, "Café", null, 200L,
                TODAY, PaymentMethod.CASH, null, SplitType.EQUAL,
                List.of(new ExpenseSplitDto(7L, 200L, null)));

        assertApiError(() -> service.update(7L, 41L, request), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Editar un gasto compartido sustituye todas sus partes anteriores. */
    @Test
    void updateSharedExpenseReplacesAllSplits() {
        when(membershipChecker.isMember(3L, 7L)).thenReturn(true);
        when(membershipChecker.isMember(3L, 9L)).thenReturn(true);

        Expense existing = new Expense(3L, 7L, 7L, 1L, "Cena", null, 1000L,
                TODAY, PaymentMethod.CARD, null, SplitType.EQUAL);
        ReflectionTestUtils.setField(existing, "id", 41L);
        when(expenseRepository.findByIdAndDeletedFalse(41L)).thenReturn(Optional.of(existing));

        ExpenseRequest request = new ExpenseRequest(3L, 9L, 1L, "Cena actualizada", "Con postre", 2000L,
                TODAY, PaymentMethod.BIZUM, null, SplitType.EXACT,
                List.of(
                        new ExpenseSplitDto(7L, 1200L, null),
                        new ExpenseSplitDto(9L, 800L, null)));

        ExpenseDto dto = service.update(7L, 41L, request);

        verify(expenseSplitRepository).deleteByIdExpenseId(41L);
        verify(expenseSplitRepository).flush();
        assertThat(dto.concept()).isEqualTo("Cena actualizada");
        assertThat(dto.payerId()).isEqualTo(9L);
        assertThat(dto.amountCents()).isEqualTo(2000L);
        assertThat(dto.splits()).hasSize(2);
    }

    /** Borrar por el creador marca {@code deleted = true}; otro usuario recibe 403 y si no existe 404. */
    @Test
    void deleteMarksExpenseDeletedAndEnforcesCreatorAndNotFound() {
        Expense existing = new Expense(null, 7L, 7L, 1L, "Café", null, 200L,
                TODAY, PaymentMethod.CASH, null, null);
        ReflectionTestUtils.setField(existing, "id", 41L);
        when(expenseRepository.findByIdAndDeletedFalse(41L)).thenReturn(Optional.of(existing));
        when(expenseRepository.findByIdAndDeletedFalse(999L)).thenReturn(Optional.empty());

        assertApiError(() -> service.delete(9L, 41L), HttpStatus.FORBIDDEN, "NOT_CREATOR");
        assertApiError(() -> service.delete(7L, 999L), HttpStatus.NOT_FOUND, "NOT_FOUND");

        service.delete(7L, 41L);
        assertThat(existing.isDeleted()).isTrue();
    }

    /** Editar y borrar un gasto refrescan {@code updatedAt} para que la sincronización lo detecte. */
    @Test
    void updateAndDeleteRefreshUpdatedAt() {
        Expense existing = new Expense(null, 7L, 7L, 1L, "Café", null, 200L,
                TODAY, PaymentMethod.CASH, null, null);
        ReflectionTestUtils.setField(existing, "id", 41L);
        ReflectionTestUtils.setField(existing, "updatedAt", 1L);
        when(expenseRepository.findByIdAndDeletedFalse(41L)).thenReturn(Optional.of(existing));

        ExpenseRequest request = new ExpenseRequest(null, null, 1L, "Café doble", null, 300L,
                TODAY, PaymentMethod.CASH, null, null, null);

        ExpenseDto updated = service.update(7L, 41L, request);
        assertThat(updated.updatedAt()).isGreaterThan(1L);

        service.delete(7L, 41L);
        assertThat(existing.isDeleted()).isTrue();
        assertThat(existing.getUpdatedAt()).isGreaterThanOrEqualTo(updated.updatedAt());
    }

    private static void assertApiError(Runnable action, HttpStatus status, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(status);
                    assertThat(apiEx.getCode()).isEqualTo(code);
                });
    }

}
