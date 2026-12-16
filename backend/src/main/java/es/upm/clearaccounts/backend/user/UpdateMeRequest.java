package es.upm.clearaccounts.backend.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code PUT /api/me} (docs/modelo-datos-y-api.md §5).
 *
 * @param name      nombre visible (2–40 caracteres).
 * @param avatarUrl ruta relativa del avatar ({@code images/...}) o {@code null}.
 */
public record UpdateMeRequest(
        @Schema(example = "Ana") @NotBlank(message = "es obligatorio") @Size(min = 2, max = 40, message = "debe tener entre 2 y 40 caracteres") String name,
        @Schema(nullable = true, example = "images/3fa1c2.jpg") @Size(max = 300, message = "máximo 300 caracteres") String avatarUrl) {

    /** Recorta el nombre antes de validar, para que {@code @Size} mida el texto limpio. */
    public UpdateMeRequest {
        name = name == null ? null : name.trim();
    }

}
