package es.upm.clearaccounts.backend.auth;

/**
 * Respuesta 202 de {@code /register} y {@code /register/resend}: un texto para enseñar al
 * usuario, porque el registro aún no ha terminado (falta el código).
 *
 * @param message texto en español.
 */
public record MessageResponse(String message) {
}
