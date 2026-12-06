package es.upm.clearaccounts.backend.auth;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de {@code POST /api/auth/register/resend}: solo el correo.
 *
 * <p>Se usa cuando el código no llega o caduca: genera uno nuevo (válido 5 minutos) y
 * envía otro correo. No reinicia los intentos fallidos, exige 60 s entre envíos y admite
 * como máximo 3 reenvíos (ver {@code AuthService.resend}). Requiere que antes se haya
 * llamado a {@code /api/auth/register} con ese correo.</p>
 *
 * @param email correo del registro pendiente.
 */
public record ResendCodeRequest(

        @Schema(description = "Correo del registro pendiente", example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email) {

    /** Normaliza el correo (minúsculas y sin espacios) al construir el record. */
    public ResendCodeRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

}
