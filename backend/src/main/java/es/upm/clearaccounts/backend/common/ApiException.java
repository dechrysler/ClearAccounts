package es.upm.clearaccounts.backend.common;

import org.springframework.http.HttpStatus;

/**
 * Error previsto de la API (correo ya registrado, código incorrecto…).
 *
 * <p>El servicio que detecta el problema elige el {@link HttpStatus} y el código de error
 * del contrato (docs/modelo-datos-y-api.md §6) y lanza esta excepción; no construye la
 * respuesta HTTP. Eso lo hace {@link GlobalExceptionHandler}, que la convierte en
 * {@link ErrorResponse}.</p>
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    /**
     * Crea el error.
     *
     * @param status  estado HTTP de la respuesta.
     * @param code    código del campo {@code error} del JSON (p. ej. {@code EMAIL_TAKEN}).
     * @param message texto en español del campo {@code message}.
     */
    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    /** @return estado HTTP de la respuesta. */
    public HttpStatus getStatus() {
        return status;
    }

    /** @return código de error del contrato. */
    public String getCode() {
        return code;
    }

}
