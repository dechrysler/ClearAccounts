package es.upm.clearaccounts.backend.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import es.upm.clearaccounts.backend.common.ApiException;

/**
 * Tests unitarios de {@link GroupService} y {@link JpaGroupMembershipChecker}.
 */
class GroupServiceTest {

    private ExpenseGroupRepository groupRepository;
    private GroupMemberRepository memberRepository;
    private GroupService service;

    @BeforeEach
    void setUp() {
        groupRepository = mock(ExpenseGroupRepository.class);
        memberRepository = mock(GroupMemberRepository.class);
        service = new GroupService(groupRepository, memberRepository);

        when(groupRepository.save(any(ExpenseGroup.class))).thenAnswer(inv -> {
            ExpenseGroup g = inv.getArgument(0);
            if (g.getId() == null) {
                ReflectionTestUtils.setField(g, "id", 3L);
            }
            return g;
        });
    }

    /** Crear un grupo genera un código de 6 dígitos, normaliza textos y añade al creador como miembro. */
    @Test
    void createGroupGeneratesSixDigitCodeAndAddsCreatorAsMember() {
        GroupRequest request = new GroupRequest("  Viaje a Sevilla  ", GroupType.TRIP, "images/sevilla.jpg");

        GroupDto dto = service.create(7L, request);

        assertThat(dto.id()).isEqualTo(3L);
        assertThat(dto.name()).isEqualTo("Viaje a Sevilla");
        assertThat(dto.type()).isEqualTo(GroupType.TRIP);
        assertThat(dto.imageUrl()).isEqualTo("images/sevilla.jpg");
        assertThat(dto.inviteCode()).matches("^\\d{6}$");
        assertThat(dto.createdBy()).isEqualTo(7L);
        assertThat(dto.deleted()).isFalse();

        ArgumentCaptor<GroupMember> captor = ArgumentCaptor.forClass(GroupMember.class);
        verify(memberRepository).save(captor.capture());
        assertThat(captor.getValue().getId().getGroupId()).isEqualTo(3L);
        assertThat(captor.getValue().getId().getUserId()).isEqualTo(7L);
    }

    /** Si el primer código generado ya existe en BD, reintenta y usa el siguiente disponible. */
    @Test
    void createGroupRetriesWhenInviteCodeCollides() {
        Iterator<String> codes = List.of("111111", "482913").iterator();
        GroupService deterministicService = new GroupService(groupRepository, memberRepository, codes::next);
        when(groupRepository.existsByInviteCode("111111")).thenReturn(true);
        when(groupRepository.existsByInviteCode("482913")).thenReturn(false);

        GroupDto dto = deterministicService.create(7L, new GroupRequest("Casa", GroupType.HOME, null));

        assertThat(dto.inviteCode()).isEqualTo("482913");
    }

    /** Una {@code imageUrl} que no empieza por {@code images/} devuelve 400 {@code VALIDATION_ERROR}. */
    @Test
    void createGroupRejectsAbsoluteImageUrl() {
        GroupRequest request = new GroupRequest("Casa", GroupType.HOME, "https://ejemplo.com/foto.jpg");

        assertApiError(() -> service.create(7L, request), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Solo el creador puede editar el grupo; otro usuario recibe 403 {@code NOT_CREATOR}. */
    @Test
    void updateEnforcesCreatorAndUpdatesFields() {
        ExpenseGroup existing = new ExpenseGroup("Casa", GroupType.HOME, null, "482913", 7L);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(groupRepository.findByIdAndDeletedFalse(3L)).thenReturn(Optional.of(existing));
        when(groupRepository.findByIdAndDeletedFalse(999L)).thenReturn(Optional.empty());

        GroupRequest updateReq = new GroupRequest("Piso centro", GroupType.FRIENDS, "images/piso.png");

        assertApiError(() -> service.update(9L, 3L, updateReq), HttpStatus.FORBIDDEN, "NOT_CREATOR");
        assertApiError(() -> service.update(7L, 999L, updateReq), HttpStatus.NOT_FOUND, "NOT_FOUND");

        GroupDto updated = service.update(7L, 3L, updateReq);
        assertThat(updated.name()).isEqualTo("Piso centro");
        assertThat(updated.type()).isEqualTo(GroupType.FRIENDS);
        assertThat(updated.imageUrl()).isEqualTo("images/piso.png");
        assertThat(updated.inviteCode()).isEqualTo("482913");
    }

    /** El copropietario puede editar el grupo; otro miembro sigue recibiendo 403 {@code NOT_CREATOR}. */
    @Test
    void coOwnerCanUpdateGroupButOtherMemberCannot() {
        ExpenseGroup existing = new ExpenseGroup("Casa", GroupType.HOME, null, "482913", 7L);
        ReflectionTestUtils.setField(existing, "id", 3L);
        existing.setCoOwner(9L);
        when(groupRepository.findByIdAndDeletedFalse(3L)).thenReturn(Optional.of(existing));
        GroupRequest updateReq = new GroupRequest("Piso centro", GroupType.FRIENDS, null);

        GroupDto updated = service.update(9L, 3L, updateReq);

        assertThat(updated.name()).isEqualTo("Piso centro");
        assertThat(updated.coOwnerId()).isEqualTo(9L);
        assertApiError(() -> service.update(11L, 3L, updateReq), HttpStatus.FORBIDDEN, "NOT_CREATOR");
    }

    /** El creador nombra copropietario a otro miembro y el grupo devuelto lleva su {@code coOwnerId}. */
    @Test
    void setCoOwnerNamesMemberAndReturnsCoOwnerId() {
        ExpenseGroup existing = groupCreatedBy7();
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 9L)).thenReturn(true);

        GroupDto dto = service.setCoOwner(7L, 3L, new CoOwnerRequest(9L));

        assertThat(dto.coOwnerId()).isEqualTo(9L);
        assertThat(existing.getCoOwnerId()).isEqualTo(9L);
        verify(groupRepository).save(existing);
    }

    /** Con {@code userId} null el creador quita al copropietario. */
    @Test
    void setCoOwnerWithNullRemovesCoOwner() {
        ExpenseGroup existing = groupCreatedBy7();
        existing.setCoOwner(9L);

        GroupDto dto = service.setCoOwner(7L, 3L, new CoOwnerRequest(null));

        assertThat(dto.coOwnerId()).isNull();
        assertThat(existing.getCoOwnerId()).isNull();
    }

    /** Solo el creador nombra copropietario: ni un miembro cualquiera ni el propio copropietario. */
    @Test
    void setCoOwnerRejectsNonCreator() {
        ExpenseGroup existing = groupCreatedBy7();
        existing.setCoOwner(9L);
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 11L)).thenReturn(true);

        assertApiError(() -> service.setCoOwner(11L, 3L, new CoOwnerRequest(11L)),
                HttpStatus.FORBIDDEN, "NOT_CREATOR");
        assertApiError(() -> service.setCoOwner(9L, 3L, new CoOwnerRequest(null)),
                HttpStatus.FORBIDDEN, "NOT_CREATOR");
        assertThat(existing.getCoOwnerId()).isEqualTo(9L);
    }

    /** El copropietario debe ser miembro del grupo y no puede ser el creador (400 {@code VALIDATION_ERROR}). */
    @Test
    void setCoOwnerRejectsNonMemberAndCreator() {
        groupCreatedBy7();
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 50L)).thenReturn(false);

        assertApiError(() -> service.setCoOwner(7L, 3L, new CoOwnerRequest(50L)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertApiError(() -> service.setCoOwner(7L, 3L, new CoOwnerRequest(7L)),
                HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    }

    /** Un grupo inexistente o borrado devuelve 404 {@code NOT_FOUND}. */
    @Test
    void setCoOwnerOnMissingGroupReturnsNotFound() {
        when(groupRepository.findByIdAndDeletedFalse(999L)).thenReturn(Optional.empty());

        assertApiError(() -> service.setCoOwner(7L, 999L, new CoOwnerRequest(9L)),
                HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    /** Unirse con código válido añade al nuevo miembro y devuelve el grupo. */
    @Test
    void joinAddsNewMemberAndReturnsGroup() {
        ExpenseGroup existing = new ExpenseGroup("Viaje", GroupType.TRIP, null, "482913", 7L);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(groupRepository.findByInviteCodeAndDeletedFalse("482913")).thenReturn(Optional.of(existing));
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 9L)).thenReturn(false);

        GroupDto dto = service.join(9L, new JoinGroupRequest("482913"));

        assertThat(dto.id()).isEqualTo(3L);
        verify(memberRepository).save(any(GroupMember.class));
    }

    /** Unirse a un grupo del que ya se es miembro devuelve 200 sin volver a insertar. */
    @Test
    void joinWhenAlreadyMemberIsIdempotent() {
        ExpenseGroup existing = new ExpenseGroup("Viaje", GroupType.TRIP, null, "482913", 7L);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(groupRepository.findByInviteCodeAndDeletedFalse("482913")).thenReturn(Optional.of(existing));
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 7L)).thenReturn(true);

        GroupDto dto = service.join(7L, new JoinGroupRequest("482913"));

        assertThat(dto.id()).isEqualTo(3L);
        verify(memberRepository, never()).save(any());
    }

    /** Un código inexistente devuelve 404 {@code INVALID_CODE}. */
    @Test
    void joinWithUnknownCodeReturnsInvalidCode() {
        when(groupRepository.findByInviteCodeAndDeletedFalse("000000")).thenReturn(Optional.empty());

        assertApiError(() -> service.join(9L, new JoinGroupRequest("000000")),
                HttpStatus.NOT_FOUND, "INVALID_CODE");
    }

    /** {@link JpaGroupMembershipChecker} exige grupo activo y pertenencia en {@code group_members}. */
    @Test
    void membershipCheckerRequiresActiveGroupAndMembership() {
        JpaGroupMembershipChecker checker = new JpaGroupMembershipChecker(groupRepository, memberRepository);
        when(groupRepository.existsByIdAndDeletedFalse(3L)).thenReturn(true);
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 7L)).thenReturn(true);
        when(memberRepository.existsByIdGroupIdAndIdUserId(3L, 99L)).thenReturn(false);
        when(groupRepository.existsByIdAndDeletedFalse(4L)).thenReturn(false);

        assertThat(checker.isMember(3L, 7L)).isTrue();
        assertThat(checker.isMember(3L, 99L)).isFalse();
        assertThat(checker.isMember(4L, 7L)).isFalse();
    }

    /** Grupo 3 creado por el usuario 7, devuelto por el repositorio simulado. */
    private ExpenseGroup groupCreatedBy7() {
        ExpenseGroup existing = new ExpenseGroup("Casa", GroupType.HOME, null, "482913", 7L);
        ReflectionTestUtils.setField(existing, "id", 3L);
        when(groupRepository.findByIdAndDeletedFalse(3L)).thenReturn(Optional.of(existing));
        return existing;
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
