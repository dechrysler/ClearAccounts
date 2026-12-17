package es.upm.clearaccounts.backend.group;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo de {@code PUT /api/groups/{id}/co-owner} (docs/modelo-datos-y-api.md §5).
 *
 * @param userId id del miembro que pasa a ser copropietario, o {@code null} para quitarlo.
 */
public record CoOwnerRequest(
        @Schema(nullable = true, example = "9") Long userId) {

}
