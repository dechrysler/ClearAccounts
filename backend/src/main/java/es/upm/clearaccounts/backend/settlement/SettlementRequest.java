package es.upm.clearaccounts.backend.settlement;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/groups/{id}/settlements} (docs/modelo-datos-y-api.md §5).
 *
 * @param fromUserId  id de quien paga.
 * @param toUserId    id de quien recibe.
 * @param amountCents importe en céntimos (> 0).
 * @param date        fecha de la liquidación ({@code yyyy-MM-dd}).
 * @param note        nota opcional (máx. 100 caracteres).
 */
public record SettlementRequest(
        @Schema(example = "9") @NotNull(message = "es obligatorio") Long fromUserId,
        @Schema(example = "7") @NotNull(message = "es obligatorio") Long toUserId,
        @Schema(example = "3000") @NotNull(message = "es obligatorio") @Min(value = 1, message = "debe ser mayor que 0") Long amountCents,
        @Schema(example = "2026-12-03") @NotNull(message = "es obligatoria") LocalDate date,
        @Schema(nullable = true) @Size(max = 100, message = "máximo 100 caracteres") String note) {

}
