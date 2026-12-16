package es.upm.clearaccounts.backend.settlement;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.upm.clearaccounts.backend.common.ApiException;
import es.upm.clearaccounts.backend.group.ExpenseGroupRepository;
import es.upm.clearaccounts.backend.group.GroupMemberRepository;

/**
 * Reglas de negocio de las liquidaciones (pagos entre miembros de un grupo):
 * {@code POST /api/groups/{id}/settlements} y {@code DELETE /api/settlements/{id}}
 * (docs/modelo-datos-y-api.md §5).
 */
@Service
public class SettlementService {

    private static final int MAX_NOTE_LENGTH = 100;

    private final SettlementRepository settlementRepository;
    private final ExpenseGroupRepository expenseGroupRepository;
    private final GroupMemberRepository groupMemberRepository;

    public SettlementService(SettlementRepository settlementRepository,
            ExpenseGroupRepository expenseGroupRepository,
            GroupMemberRepository groupMemberRepository) {
        this.settlementRepository = settlementRepository;
        this.expenseGroupRepository = expenseGroupRepository;
        this.groupMemberRepository = groupMemberRepository;
    }

    /**
     * Crea una liquidación en un grupo activo.
     *
     * <p>Reglas: el grupo debe existir y no estar borrado (404 {@code NOT_FOUND}); quien
     * llama debe ser miembro (403 {@code NOT_MEMBER}); {@code fromUserId} y
     * {@code toUserId} deben ser distintos, miembros del grupo y uno de ellos debe ser
     * quien llama; y el importe debe ser mayor que 0 (400 {@code VALIDATION_ERROR}).</p>
     *
     * @param currentUserId id del usuario del JWT.
     * @param groupId       id del grupo.
     * @param request       datos de la liquidación ya validados por {@code @Valid}.
     * @return la liquidación creada.
     */
    @Transactional
    public SettlementDto create(long currentUserId, Long groupId, SettlementRequest request) {
        if (!expenseGroupRepository.existsByIdAndDeletedFalse(groupId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Grupo no encontrado");
        }
        if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_MEMBER", "No eres miembro de este grupo");
        }

        Long fromUserId = request.fromUserId();
        Long toUserId = request.toUserId();
        if (fromUserId == null || toUserId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "fromUserId y toUserId: son obligatorios");
        }
        if (fromUserId.equals(toUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "fromUserId y toUserId deben ser distintos");
        }
        if (!fromUserId.equals(currentUserId) && !toUserId.equals(currentUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Uno de los dos usuarios debe ser el usuario autenticado");
        }
        if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, fromUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "fromUserId: debe ser miembro del grupo");
        }
        if (!groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, toUserId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "toUserId: debe ser miembro del grupo");
        }
        if (request.amountCents() == null || request.amountCents() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "amountCents: debe ser mayor que 0");
        }
        if (request.date() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "date: es obligatoria");
        }
        String note = normalizeNote(request.note());

        Settlement saved = settlementRepository.save(new Settlement(groupId, fromUserId, toUserId,
                request.amountCents(), request.date(), note, currentUserId));
        return SettlementDto.from(saved);
    }

    /**
     * Borra lógicamente una liquidación ({@code deleted = true}) para propagarlo en la
     * sincronización. Solo puede hacerlo quien la creó (403 {@code NOT_CREATOR}); si no
     * existe (o ya estaba borrada) responde 404 {@code NOT_FOUND}.
     *
     * @param currentUserId id del usuario del JWT.
     * @param settlementId  id de la liquidación.
     */
    @Transactional
    public void delete(long currentUserId, Long settlementId) {
        Settlement settlement = settlementRepository.findByIdAndDeletedFalse(settlementId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND",
                        "Liquidación no encontrada"));
        if (!settlement.getCreatedBy().equals(currentUserId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_CREATOR",
                    "Solo el creador puede borrar esta liquidación");
        }
        settlement.markDeleted();
        settlementRepository.save(settlement);
    }

    private static String normalizeNote(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_NOTE_LENGTH) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "note: máximo 100 caracteres");
        }
        return trimmed;
    }

}
