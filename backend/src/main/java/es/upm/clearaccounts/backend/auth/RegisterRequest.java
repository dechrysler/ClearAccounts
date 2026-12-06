package es.upm.clearaccounts.backend.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo JSON de {@code POST /api/auth/register}: los datos del formulario de registro.
 *
 * <p>Es el primer paso del flujo de alta. El servicio NO crea todavía el usuario: guarda
 * estos datos en {@code pending_registrations} y envía un código al correo. La cuenta se
 * crea cuando se confirma ese código en {@code POST /api/auth/register/verify}.</p>
 *
 * <p>Las anotaciones de validación (paquete {@code jakarta.validation}) se comprueban
 * antes de llamar al controlador: si algo falla, Spring responde 400
 * {@code VALIDATION_ERROR} y no se ejecuta nada. Los mensajes van en español porque son
 * los que puede ver el usuario.</p>
 *
 * @param name     nombre visible: obligatorio, entre 2 y 40 caracteres.
 * @param email    correo: obligatorio, con formato válido y como máximo 120 caracteres.
 * @param password contraseña: obligatoria, entre 8 y 72 caracteres (límite de BCrypt en
 *                 <b>bytes</b>, no en caracteres; 72 'ñ' = 144 bytes → 400).
 */
public record RegisterRequest(

        // @NotBlank: no puede ser null ni quedar vacío ni ser solo espacios.
        // @Size: longitud mínima y máxima (en caracteres).
        // @Schema: solo documentación (Swagger UI muestra la descripción y el ejemplo).
        @Schema(description = "Nombre visible del usuario", example = "Ana")
        @NotBlank(message = "El nombre es obligatorio")
        @Size(min = 2, max = 40, message = "El nombre debe tener entre 2 y 40 caracteres")
        String name,

        // @Email comprueba que tiene forma de correo (algo@algo.algo). No comprueba que exista.
        @Schema(description = "Correo de la cuenta; se guarda en minúsculas", example = "ana@example.com")
        @NotBlank(message = "El correo es obligatorio")
        @Email(message = "El correo no es válido")
        @Size(max = 120, message = "El correo no puede pasar de 120 caracteres")
        String email,

        // 72 es el máximo que admite BCrypt: por encima, la parte extra se ignoraría y dos
        // contraseñas distintas podrían considerarse iguales. Por eso se rechaza antes.
        // Ojo: @Size cuenta CARACTERES y BCrypt cuenta BYTES; el límite en bytes lo
        // comprueba isPasswordWithinBcryptLimit() más abajo.
        @Schema(description = "Contraseña en claro (el servidor guarda solo su hash BCrypt)",
                example = "secreta123")
        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 72, message = "La contraseña debe tener entre 8 y 72 caracteres")
        String password) {

    /**
     * Normaliza el nombre y el correo justo al construir el record.
     *
     * <p>Así la validación de {@code @Size} se aplica sobre el texto ya recortado (un
     * nombre con espacios sobrantes no "cuela") y el correo siempre llega al servicio en
     * minúsculas y sin espacios. La contraseña NO se toca: los espacios pueden formar
     * parte de una contraseña válida.</p>
     */
    // Un "constructor compacto" de record se ejecuta antes de asignar los componentes:
    // permite transformar los valores de entrada sin repetir la lista de parámetros.
    public RegisterRequest {
        name = name == null ? null : name.trim();
        // Locale.ROOT evita que la conversión a minúsculas dependa del idioma del servidor
        // (el turco, por ejemplo, convierte "I" en "ı" si se usa Locale.getDefault()).
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Comprueba que la contraseña no pasa de 72 bytes en UTF-8 (el límite de BCrypt).
     *
     * <p>Por qué hace falta además de {@code @Size(max = 72)}: {@code @Size} cuenta
     * caracteres, pero BCrypt cuenta bytes, y en UTF-8 la "ñ" o una vocal con tilde ocupan
     * 2 bytes. Una contraseña de 72 "ñ" pasa {@code @Size} pero ocupa 144 bytes; sin esta
     * comprobación, el {@code BCryptPasswordEncoder} de Spring Security 7 lanzaría un error
     * y el usuario vería un 500. Con ella recibe un 400 {@code VALIDATION_ERROR} que se
     * entiende.</p>
     *
     * @return {@code true} si la contraseña cabe en 72 bytes (o es null: de eso ya se
     *         encarga {@code @NotBlank}).
     */
    // @AssertTrue sobre un método "isXxx()": Bean Validation lo llama al validar el
    // @RequestBody y, si devuelve false, da el error con este mensaje. No es público para
    // que Jackson y Swagger no lo confundan con un campo más del JSON.
    @AssertTrue(message = "La contraseña es demasiado larga: como máximo 72 bytes "
            + "(la ñ y las tildes ocupan 2 bytes)")
    boolean isPasswordWithinBcryptLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

}
