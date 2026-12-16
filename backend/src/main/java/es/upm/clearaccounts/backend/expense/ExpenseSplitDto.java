package es.upm.clearaccounts.backend.expense;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Participación de un miembro en un gasto compartido tal y como viaja en el JSON
 * (docs/modelo-datos-y-api.md §3).
 *
 * @param userId      id del participante.
 * @param amountCents parte que le corresponde en céntimos (>= 0).
 * @param percentBp   porcentaje en puntos básicos (100 % = 10000) solo en {@code PERCENT};
 *                    si no, {@code null}.
 */
public record ExpenseSplitDto(
        @Schema(example = "7") @NotNull Long userId,
        @Schema(example = "3000") @NotNull @Min(0) Long amountCents,
        @Schema(example = "5000") @Min(0) @Max(10000) Integer percentBp) {

    /**
     * Convierte la entidad {@link ExpenseSplit} al DTO del contrato.
     *
     * @param split entidad leída de la base de datos.
     * @return representación JSON.
     */
    public static ExpenseSplitDto from(ExpenseSplit split) {
        return new ExpenseSplitDto(split.getId().getUserId(), split.getAmountCents(), split.getPercentBp());
    }

}
