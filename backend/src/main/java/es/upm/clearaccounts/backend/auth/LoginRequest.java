package es.upm.clearaccounts.backend.auth;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de {@code POST /api/auth/login}: correo y contraseña.
 *
 * <p>Si coinciden con un usuario registrado, el servidor crea una sesión y responde 200
 * con {@code {token, user}}. Si falla cualquiera de los dos, responde siempre 401
 * {@code BAD_CREDENTIALS} con el mismo mensaje, para no revelar qué correos existen.</p>
 *
 * @param email    correo de la cuenta.
 * @param password contraseña en claro (se compara con el hash BCrypt guardado).
 */
public record LoginRequest(

        @Schema(description = "Correo de la cuenta", example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        @Schema(description = "Contraseña en claro (se compara con el hash BCrypt guardado)",
                example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(max = 72, message = "La contraseña no puede pasar de 72 caracteres")
        String password) {

    /** Normaliza el correo (minúsculas y sin espacios) al construir el record. */
    public LoginRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

}
