package es.upm.clearaccounts.backend.group;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Cuerpo de {@code POST /api/groups/join} (docs/modelo-datos-y-api.md §5).
 *
 * @param code código de invitación de 6 dígitos.
 */
public record JoinGroupRequest(
        @Schema(example = "482913") @NotBlank(message = "es obligatorio") @Pattern(regexp = "^\\d{6}$", message = "debe tener exactamente 6 dígitos") String code) {

}
