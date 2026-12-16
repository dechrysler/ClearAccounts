package es.upm.clearaccounts.backend.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.group.ExpenseGroupRepository;
import es.upm.clearaccounts.backend.group.GroupMemberRepository;

/**
 * Tests unitarios de {@link SettlementService}: reglas de creación y borrado lógico.
 */
class SettlementServiceTest {

    private static final LocalDate TODAY = LocalDate.now();

    private SettlementRepository settlementRepository;
    private ExpenseGroupRepository groupRepository;
    private GroupMemberRepository memberRepository;
    private SettlementService service;

    @BeforeEach
    void setUp() {
        settlementRepository = mock(SettlementRepository.class);
        groupRepository = mock(ExpenseGroupRepository.class);
        memberRepository = mock(GroupMemberRepository.class);
        service = new SettlementService(settlementRepository, groupRepository, memberRepository);

        when(groupRepository.existsByIdAndDeletedFalse(3L)).thenReturn(true);
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 7L)).thenReturn(true);
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 9L)).thenReturn(true);
        when(settlementRepository.save(any(Settlement.class))).thenAnswer(inv -> {
            Settlement s = inv.getArgument(0);
            if (s.getId() == null) {
                ReflectionTestUtils.setField(s, "id", 5L);
            }
            return s;
        });
    }

    /** Crear una liquidación válida (de mí hacia otro miembro) la guarda y normaliza la nota. */
    @Test
    void createValidSettlementSucceeds() {
        SettlementDto dto = service.create(7L, 3L,
                new SettlementRequest(7L, 9L, 3000L, TODAY, "  Pagado en Bizum  "));

        assertThat(dto.id()).isEqualTo(5L);
        assertThat(dto.groupId()).isEqualTo(3L);
        assertThat(dto.fromUserId()).isEqualTo(7L);
        assertThat(dto.toUserId()).isEqualTo(9L);
        assertThat(dto.amountCents()).isEqualTo(3000L);
        assertThat(dto.date()).isEqualTo(TODAY);
        assertThat(dto.note()).isEqualTo("Pagado en Bizum");
        assertThat(dto.createdBy()).isEqualTo(7L);
        assertThat(dto.deleted()).isFalse();
    }

    /** Un grupo inexistente o borrado da 404 {@code NOT_FOUND}. */
    @Test
    void createInMissingOrDeletedGroupReturnsNotFound() {
        when(groupRepository.existsByIdAndDeletedFalse(99L)).thenReturn(false);

        assertApiError(() -> service.create(7L, 99L,
                new SettlementRequest(7L, 9L, 3000L, TODAY, null)),
                HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    /** Quien llama debe ser miembro del grupo: si no, 403 {@code NOT_MEMBER}. */
    @Test
    void createByNonMemberReturnsNotMember() {
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 99L)).thenReturn(false);

        assertApiError(() -> service.create(99L, 3L,
                new SettlementRequest(99L, 7L, 3000L, TODAY, null)),
                HttpStatus.FORBIDDEN, "NOT_MEMBER");
    }

    /** Origen y destino deben ser distintos. */
    @Test
    void createWithSameFromAndToReturnsValidationError() {
        assertApiError(() -> service.create(7L, 3L,
                new SettlementRequest(7L, 7L, 3000L, TODAY, null)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Uno de los dos usuarios debe ser quien llama, aunque ambos sean miembros. */
    @Test
    void createWhenNeitherUserIsCallerReturnsValidationError() {
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 11L)).thenReturn(true);

        assertApiError(() -> service.create(7L, 3L,
                new SettlementRequest(9L, 11L, 3000L, TODAY, null)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Los dos usuarios deben ser miembros del grupo. */
    @Test
    void createWithNonMemberParticipantReturnsValidationError() {
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 11L)).thenReturn(false);

        assertApiError(() -> service.create(7L, 3L,
                new SettlementRequest(7L, 11L, 3000L, TODAY, null)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** El importe debe ser mayor que 0. */
    @Test
    void createWithNonPositiveAmountReturnsValidationError() {
        assertApiError(() -> service.create(7L, 3L,
                new SettlementRequest(7L, 9L, 0L, TODAY, null)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** La nota no puede superar 100 caracteres. */
    @Test
    void createWithTooLongNoteReturnsValidationError() {
        assertApiError(() -> service.create(7L, 3L,
                new SettlementRequest(7L, 9L, 3000L, TODAY, "x".repeat(101))),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Borrar marca {@code deleted = true}; solo el creador puede (403) y si no existe da 404. */
    @Test
    void deleteEnforcesCreatorAndNotFoundAndMarksDeleted() {
        Settlement existing = new Settlement(3L, 9L, 7L, 3000L, TODAY, null, 9L);
        ReflectionTestUtils.setField(existing, "id", 5L);
        when(settlementRepository.findByIdAndDeletedFalse(5L)).thenReturn(Optional.of(existing));
        when(settlementRepository.findByIdAndDeletedFalse(404L)).thenReturn(Optional.empty());

        assertApiError(() -> service.delete(7L, 5L), HttpStatus.FORBIDDEN, "NOT_CREATOR");
        assertApiError(() -> service.delete(9L, 404L), HttpStatus.NOT_FOUND, "NOT_FOUND");
        assertThat(existing.isDeleted()).isFalse();

        service.delete(9L, 5L);
        assertThat(existing.isDeleted()).isTrue();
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
