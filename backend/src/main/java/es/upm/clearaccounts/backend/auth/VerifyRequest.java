package es.upm.clearaccounts.backend.auth;

import es.upm.clearaccounts.backend.common.Emails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/auth/register/verify}: el código recibido por correo y la
 * misma contraseña del registro (defensa contra el secuestro previo de la cuenta, ver
 * {@code AuthService.verify}).
 *
 * @param email    correo con el que se pidió el registro.
 * @param code     código de 6 dígitos.
 * @param password contraseña usada en {@code /register}.
 */
public record VerifyRequest(

        @Schema(example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        @Schema(example = "482913")
        @NotBlank(message = "El código es obligatorio")
        @Pattern(regexp = "\\d{6}", message = "El código debe tener 6 dígitos")
        String code,

        // Mismas reglas que en RegisterRequest: si no las cumple, no puede ser la del registro.
        @Schema(example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        String password) {

    /** Normaliza el correo antes de validar. */
    public VerifyRequest {
        email = Emails.normalize(email);
    }

    /**
     * Mismo límite de 72 bytes que en el registro. Aquí no evita ningún 500 (comparar con
     * BCrypt no lanza error), pero así una contraseña que nunca pudo registrarse recibe el
     * mismo 400 que en {@code /register}.
     *
     * @return true si cabe (o es null).
     */
    @AssertTrue(message = RegisterRequest.PASSWORD_TOO_LONG)
    boolean isPasswordWithinBcryptLimit() {
        return RegisterRequest.fitsInBcrypt(password);
    }

}
