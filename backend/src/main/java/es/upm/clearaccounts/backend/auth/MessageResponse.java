package es.upm.clearaccounts.backend.auth;

/**
 * Respuesta sencilla con un mensaje para el usuario.
 *
 * <p>La usan {@code POST /api/auth/register} y {@code POST /api/auth/register/resend}
 * (ambas 202 Accepted), porque en esos pasos la operación no ha terminado: falta que el
 * usuario introduzca el código del correo.</p>
 *
 * @param message texto en español que la app puede enseñar tal cual.
 */
public record MessageResponse(String message) {
}
