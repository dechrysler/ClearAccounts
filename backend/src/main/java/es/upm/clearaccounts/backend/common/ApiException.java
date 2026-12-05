package es.upm.clearaccounts.backend.common;

import org.springframework.http.HttpStatus;

/**
 * Excepción propia para los errores "de negocio" del backend.
 *
 * <p>Cuando algo esperado falla (por ejemplo, un correo ya está registrado o el token no
 * vale), el código lanza esta excepción con un {@link HttpStatus} y un código de error en
 * texto. El {@link GlobalExceptionHandler} la captura y la convierte en el JSON
 * {@code {"error": "CODIGO", "message": "..."}}. Así los servicios no tienen que saber
 * nada de HTTP ni de respuestas: solo lanzan la excepción y el consejo global se encarga.</p>
 *
 * <p>Participa en todo el flujo de registro y login: es el "transporte" de los errores
 * 409 {@code EMAIL_TAKEN}, 400 {@code WRONG_CODE} / {@code CODE_EXPIRED},
 * 401 {@code BAD_CREDENTIALS} y 401 {@code UNAUTHORIZED}.</p>
 */
// Al extender RuntimeException es una excepción "no comprobada": no hay que declararla
// en el throws de cada método ni envolverla en try/catch. Spring la trata como un error
// de ejecución y, por defecto, deshace la transacción abierta (rollback).
public class ApiException extends RuntimeException {

    /** Código HTTP que tendrá la respuesta (400, 401, 404, 409…). */
    private final HttpStatus status;

    /** Código de error corto que la app lee en el JSON (p. ej. {@code EMAIL_TAKEN}). */
    private final String code;

    /**
     * Crea la excepción con su estado HTTP, su código de error y un mensaje en español.
     *
     * @param status  código HTTP de la respuesta (400, 401, 404, 409…).
     * @param code    código de error que va en el campo {@code error} del JSON.
     * @param message mensaje explicativo en español para el campo {@code message}.
     */
    public ApiException(HttpStatus status, String code, String message) {
        // super(message) guarda el texto, que se recupera luego con getMessage().
        super(message);
        this.status = status;
        this.code = code;
    }

    /** @return el estado HTTP que debe devolver el servidor. */
    public HttpStatus getStatus() {
        return status;
    }

    /** @return el código de error corto que viaja en el JSON. */
    public String getCode() {
        return code;
    }

}
