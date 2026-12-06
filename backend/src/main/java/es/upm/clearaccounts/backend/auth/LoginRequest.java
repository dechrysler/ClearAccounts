package es.upm.clearaccounts.backend.auth;

import es.upm.clearaccounts.backend.common.Emails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/auth/login}.
 *
 * @param email    correo de la cuenta.
 * @param password contraseña en claro.
 */
public record LoginRequest(

        @Schema(example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        @Schema(example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede pasar de 72 caracteres")
        String password) {

    /** Normaliza el correo antes de validar. */
    public LoginRequest {
        email = Emails.normalize(email);
    }

}
