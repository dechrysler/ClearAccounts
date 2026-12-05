package es.upm.clearaccounts.backend.auth;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de {@code POST /api/auth/register/verify}: el correo y el código de 6
 * dígitos que el usuario ha recibido.
 *
 * <p>Es el segundo paso del registro. Si el código es correcto y no ha caducado, el
 * servidor crea el usuario, borra el registro pendiente y abre una sesión (responde
 * 201 con {@code {token, user}}).</p>
 *
 * @param email correo con el que se pidió el registro.
 * @param code  código de exactamente 6 dígitos.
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
        String code) {

    /** Normaliza el correo (minúsculas y sin espacios) al construir el record. */
    public VerifyRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

}
