package es.upm.clearaccounts.backend.auth;

import es.upm.clearaccounts.backend.user.UserDto;

/**
 * Respuesta común de registro verificado y login: el JWT y el usuario.
 *
 * <p>La app guarda el token (cifrado, en SharedPreferences o Android Keystore) y a partir
 * de ahí lo manda en la cabecera {@code Authorization: Bearer ...}. El token es un
 * <b>JWT</b>: tres partes separadas por puntos ({@code header.payload.firma}), legible pero
 * no modificable, y caduca a los 30 días. El usuario se incluye para no tener que llamar a
 * {@code /api/me} justo después.</p>
 *
 * @param token JWT firmado con HS256.
 * @param user  datos públicos del usuario.
 */
public record AuthResponse(String token, UserDto user) {
}
