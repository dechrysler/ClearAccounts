package es.upm.clearaccounts.backend.auth;

import es.upm.clearaccounts.backend.common.Emails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/auth/register/resend}.
 *
 * @param email correo del registro pendiente.
 */
public record ResendCodeRequest(

        @Schema(example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email) {

    /** Normaliza el correo antes de validar. */
    public ResendCodeRequest {
        email = Emails.normalize(email);
    }

}
