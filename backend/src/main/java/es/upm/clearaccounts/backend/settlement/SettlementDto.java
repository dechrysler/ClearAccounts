package es.upm.clearaccounts.backend.settlement;

import java.time.LocalDate;

/**
 * Liquidación tal y como viaja en el JSON (objeto {@code Settlement} de
 * docs/modelo-datos-y-api.md §3).
 *
 * @param id          id de la liquidación.
 * @param groupId     id del grupo.
 * @param fromUserId  id de quien paga.
 * @param toUserId    id de quien recibe.
 * @param amountCents importe en céntimos (> 0).
 * @param date        fecha de la liquidación ({@code yyyy-MM-dd}).
 * @param note        nota opcional.
 * @param createdBy   id del usuario que la creó.
 * @param createdAt   milisegundos de creación.
 * @param updatedAt   milisegundos de última modificación.
 * @param deleted     {@code true} si está borrada lógicamente.
 */
public record SettlementDto(
        Long id,
        Long groupId,
        Long fromUserId,
        Long toUserId,
        long amountCents,
        LocalDate date,
        String note,
        Long createdBy,
        long createdAt,
        long updatedAt,
        boolean deleted) {

    /**
     * Convierte la entidad {@link Settlement} al DTO del contrato.
     *
     * @param settlement entidad guardada en la base de datos.
     * @return representación JSON.
     */
    public static SettlementDto from(Settlement settlement) {
        return new SettlementDto(
                settlement.getId(),
                settlement.getGroupId(),
                settlement.getFromUserId(),
                settlement.getToUserId(),
                settlement.getAmountCents(),
                settlement.getSettlementDate(),
                settlement.getNote(),
                settlement.getCreatedBy(),
                settlement.getCreatedAt(),
                settlement.getUpdatedAt(),
                settlement.isDeleted());
    }

}
