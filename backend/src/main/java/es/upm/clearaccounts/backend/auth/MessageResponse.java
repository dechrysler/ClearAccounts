package es.upm.clearaccounts.backend.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Respuesta sencilla con un mensaje para el usuario.
 *
 * <p>La usan {@code POST /api/auth/register} y {@code POST /api/auth/register/resend}
 * (ambas 202 Accepted), porque en esos pasos la operación no ha terminado: falta que el
 * usuario introduzca el código del correo.</p>
 *
 * @param message texto en español que la app puede enseñar tal cual.
 */
public record MessageResponse(
        @Schema(description = "Mensaje en español listo para enseñar en la app",
                example = "Te hemos enviado un código a tu correo")
        String message) {
}
