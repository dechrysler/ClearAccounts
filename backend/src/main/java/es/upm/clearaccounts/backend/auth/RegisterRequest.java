package es.upm.clearaccounts.backend.auth;

import java.nio.charset.StandardCharsets;

import es.upm.clearaccounts.backend.common.Emails;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/auth/register}. Si una anotación falla, Spring responde 400
 * {@code VALIDATION_ERROR} sin llamar al servicio.
 *
 * @param name     nombre visible (2–40 caracteres).
 * @param email    correo (formato válido, máx. 120).
 * @param password contraseña (8–72 caracteres y como mucho 72 bytes).
 */
public record RegisterRequest(

        @NotBlank(message = "El nombre es obligatorio")
        @Size(min = 2, max = 40, message = "El nombre debe tener entre 2 y 40 caracteres")
        String name,

        @Schema(example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        @Schema(example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        String password) {

    /** Máximo que admite BCrypt; lo que pase de ahí no se podría hashear. */
    static final int MAX_PASSWORD_BYTES = 72;

    /** Mensaje del límite en bytes, compartido con {@link VerifyRequest}. */
    static final String PASSWORD_TOO_LONG = "La contraseña es demasiado larga: como máximo "
            + MAX_PASSWORD_BYTES + " bytes (la ñ y las tildes ocupan 2 bytes)";

    /**
     * Recorta el nombre y normaliza el correo antes de validar, para que {@code @Size} mida
     * el texto limpio. La contraseña no se toca: los espacios pueden ser parte de ella.
     */
    public RegisterRequest {
        name = name == null ? null : name.trim();
        email = Emails.normalize(email);
    }

    /**
     * Límite de BCrypt en bytes: {@code @Size} cuenta caracteres, y 72 «ñ» son 144 bytes.
     * Sin esta regla, BCrypt lanzaría un error al hashear y el usuario vería un 500.
     *
     * @return true si cabe (o si es null: eso lo dice {@code @NotBlank}).
     */
    @AssertTrue(message = PASSWORD_TOO_LONG)
    boolean isPasswordWithinBcryptLimit() {
        return fitsInBcrypt(password);
    }

    /**
     * Dice si una contraseña cabe en los 72 bytes de BCrypt (en UTF-8).
     *
     * @param password contraseña o null.
     * @return true si cabe o es null.
     */
    static boolean fitsInBcrypt(String password) {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES;
    }

}
