package es.upm.clearaccounts.backend.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de {@code POST /api/auth/register/verify}: el correo, el código de 6
 * dígitos que el usuario ha recibido y la contraseña que usó al registrarse.
 *
 * <p>Es el segundo paso del registro. Si el código es correcto, no ha caducado y la
 * contraseña coincide con la del registro pendiente, el servidor crea el usuario,
 * borra el registro pendiente y responde 201 con {@code {token, user}}.</p>
 *
 * <p><b>Defensa contra secuestro de cuenta:</b> un atacante que conozca el correo de
 * una víctima puede llamar a {@code /register} con ese correo y una contraseña suya,
 * sobrescribiendo el registro pendiente. Sin esta comprobación, la víctima recibiría
 * un código, lo introduciría y la cuenta se crearía con la contraseña del atacante.
 * Exigir la contraseña original en {@code verify} garantiza que solo quien la
 * conoce (el dueño real del correo) puede completar el registro.</p>
 *
 * @param email    correo con el que se pidió el registro.
 * @param code     código de exactamente 6 dígitos.
 * @param password contraseña en claro que usó el usuario al registrarse (se comprueba
 *                 contra el hash guardado en el registro pendiente).
 */
public record VerifyRequest(

        @Schema(description = "Correo con el que se pidió el registro", example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        // @NotBlank para que no llegue vacío y @Pattern para exigir seis dígitos (0-9).
        // "\d{6}" en Java se escribe "\\d{6}" porque la barra invertida hay que escaparla.
        @Schema(description = "Código de 6 dígitos recibido por correo", example = "482913")
        @NotBlank(message = "El código es obligatorio")
        @Pattern(regexp = "\\d{6}", message = "El código debe tener 6 dígitos")
        String code,

        // Las mismas reglas que en RegisterRequest: si no las cumple, no puede ser la
        // contraseña con la que se registró.
        @Schema(description = "La misma contraseña que se envió en /api/auth/register "
                + "(se compara con el hash guardado)", example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        String password) {

    /** Normaliza el correo (minúsculas y sin espacios) al construir el record. */
    public VerifyRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Comprueba que la contraseña no pasa de 72 bytes en UTF-8 (el límite de BCrypt).
     *
     * <p>Misma comprobación que en {@link RegisterRequest}: {@code @Size} cuenta
     * caracteres y BCrypt cuenta bytes (la "ñ" y las tildes ocupan 2). Sin ella, una
     * contraseña de 72 "ñ" llegaría a BCrypt y acabaría en un 500.</p>
     *
     * @return {@code true} si la contraseña cabe en 72 bytes (o es null: de eso ya se
     *         encarga {@code @NotBlank}).
     */
    @AssertTrue(message = "La contraseña es demasiado larga: como máximo 72 bytes "
            + "(la ñ y las tildes ocupan 2 bytes)")
    boolean isPasswordWithinBcryptLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

}
