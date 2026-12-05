package es.upm.clearaccounts.backend.common;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de cualquier respuesta de error del backend.
 *
 * <p>El contrato (docs/modelo-datos-y-api.md §6) dice que los errores siempre tienen la
 * forma {@code {"error": "CODIGO", "message": "texto en español"}}. Este record define
 * exactamente esos dos campos; {@link GlobalExceptionHandler} lo rellena y Spring lo
 * serializa a JSON.</p>
 *
 * <p>Se usa en todos los endpoints, también en los de registro y login.</p>
 *
 * @param error   código corto y estable que la app interpreta (p. ej. {@code EMAIL_TAKEN}).
 * @param message texto en español que se le puede enseñar al usuario.
 */
// Un "record" de Java es una clase inmutable que genera sola el constructor, los getters
// (aquí error() y message(), sin "get") y equals/hashCode/toString. Jackson lo serializa
// como un objeto JSON con los nombres de sus componentes.
public record ErrorResponse(
        @Schema(description = "Código corto y estable que interpreta la app",
                example = "EMAIL_TAKEN")
        String error,
        @Schema(description = "Texto en español que se le puede enseñar al usuario",
                example = "Ya existe una cuenta con ese correo")
        String message) {
}
