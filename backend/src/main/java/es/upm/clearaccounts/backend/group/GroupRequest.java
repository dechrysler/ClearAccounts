package es.upm.clearaccounts.backend.group;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/groups} y {@code PUT /api/groups/{id}}
 * (docs/modelo-datos-y-api.md §5).
 *
 * @param name     nombre del grupo (2–40 caracteres).
 * @param type     tipo de grupo ({@link GroupType}).
 * @param imageUrl ruta relativa de la imagen (p. ej. {@code images/3fa1c2.jpg}) o {@code null}.
 */
public record GroupRequest(
        @Schema(example = "Viaje a Sevilla") @NotBlank(message = "es obligatorio") @Size(min = 2, max = 40, message = "debe tener entre 2 y 40 caracteres") String name,
        @Schema(example = "TRIP") @NotNull(message = "es obligatorio") GroupType type,
        @Schema(nullable = true, example = "images/3fa1c2.jpg") @Size(max = 300, message = "máximo 300 caracteres") String imageUrl) {

}
