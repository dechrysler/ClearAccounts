package es.upm.clearaccounts.backend.auth;

import es.upm.clearaccounts.backend.user.UserDto;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Respuesta del registro verificado y del login. Incluye el usuario para que la app no
 * tenga que llamar a {@code /api/me} justo después.
 *
 * @param token JWT que la app manda luego como {@code Authorization: Bearer <token>}.
 * @param user  datos públicos del usuario.
 */
public record AuthResponse(
        // Ejemplo falso: solo enseña la forma del JWT en Swagger.
        @Schema(example = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI3In0.firma")
        String token,
        UserDto user) {
}
