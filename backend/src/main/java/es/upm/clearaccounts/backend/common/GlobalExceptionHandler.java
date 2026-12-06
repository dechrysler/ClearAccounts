package es.upm.clearaccounts.backend.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Traduce cualquier excepción que llegue a la capa web en el JSON de error del contrato.
 *
 * <p>Sin esta clase, Spring devolvería páginas de error HTML o JSON con otro formato. Con
 * ella, TODOS los errores salen como {@code {"error": "...", "message": "..."}} y la app
 * Android puede interpretarlos siempre igual. Es la pieza que hace que los errores
 * {@code VALIDATION_ERROR}, {@code WRONG_CODE}, {@code CODE_EXPIRED},
 * {@code BAD_CREDENTIALS} y {@code UNAUTHORIZED} del registro/login tengan el formato
 * acordado.</p>
 */
// @RestControllerAdvice = @ControllerAdvice + @ResponseBody. Registra esta clase como
// "consejo global": sus métodos @ExceptionHandler se ejecutan cuando un controlador (o un
// interceptor) lanza una excepción, y lo que devuelvan se escribe como JSON.
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Logger de la clase: sirve para dejar rastro de los errores inesperados en consola. */
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Errores de negocio lanzados a propósito con {@link ApiException}: usa el estado y el
     * código que trae la propia excepción.
     *
     * @param ex la excepción de negocio.
     * @return respuesta con su código HTTP y el JSON de error.
     */
    // @ExceptionHandler declara qué tipo de excepción atiende este método. Spring elige el
    // más específico: ApiException antes que Exception.
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        // ResponseEntity permite elegir el código HTTP y el cuerpo a la vez.
        return ResponseEntity.status(ex.getStatus())
                .body(new ErrorResponse(ex.getCode(), ex.getMessage()));
    }

    /**
     * Errores de validación de los DTOs (campos con {@code @NotBlank}, {@code @Email}…).
     *
     * <p>Devuelve 400 {@code VALIDATION_ERROR} e indica el primer campo que ha fallado,
     * con el formato {@code "nombreDelCampo: explicación"}.</p>
     *
     * @param ex excepción que lanza Spring al validar un {@code @RequestBody} con {@code @Valid}.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        // getBindingResult() contiene todos los fallos; nos quedamos con el primero para
        // no liar al usuario con una lista larga.
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                // Cada FieldError sabe el nombre del campo y el mensaje que pusimos en la anotación.
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .orElse("Datos no válidos");
        return badRequest(message);
    }

    /**
     * El cliente envió un cuerpo que no es JSON válido (o le faltan llaves, comillas…).
     *
     * @param ex excepción de Jackson al leer el cuerpo de la petición.
     * @return 400 {@code VALIDATION_ERROR} con un mensaje genérico.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return badRequest("JSON mal formado");
    }

    /**
     * La ruta pedida no existe (por ejemplo, {@code GET /api/no-existe}).
     *
     * @param ex excepción que lanza Spring al no encontrar un recurso o controlador.
     * @return 404 {@code NOT_FOUND}.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse("NOT_FOUND", "Recurso no encontrado"));
    }

    /**
     * Se usó un método HTTP que la ruta no admite (por ejemplo, {@code DELETE /api/me}).
     *
     * @param ex excepción de Spring por método no soportado.
     * @return 405 {@code METHOD_NOT_ALLOWED}.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(new ErrorResponse("METHOD_NOT_ALLOWED", "Método HTTP no permitido"));
    }

    /**
     * El cliente envió el cuerpo con un {@code Content-Type} que no es JSON (por ejemplo
     * {@code text/plain} o un formulario).
     *
     * <p>Sin este método, la excepción caería en {@link #handleUnexpected} y el cliente
     * vería un 500 "Error interno", que es falso: el fallo es suyo y tiene arreglo.</p>
     *
     * @param ex excepción de Spring por tipo de contenido no soportado.
     * @return 415 {@code UNSUPPORTED_MEDIA_TYPE}.
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(new ErrorResponse("UNSUPPORTED_MEDIA_TYPE",
                        "El cuerpo debe ser JSON (Content-Type: application/json)"));
    }

    /**
     * Un parámetro de la URL no tiene el tipo esperado (por ejemplo {@code ?since=abc}
     * cuando se espera un número).
     *
     * @param ex excepción de Spring al no poder convertir el parámetro.
     * @return 400 {@code VALIDATION_ERROR} con el nombre del parámetro.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return badRequest(ex.getName() + ": valor no válido");
    }

    /**
     * Falta un parámetro obligatorio de la URL (por ejemplo {@code ?since=}).
     *
     * @param ex excepción de Spring por parámetro que falta.
     * @return 400 {@code VALIDATION_ERROR} con el nombre del parámetro.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        return badRequest(ex.getParameterName() + ": es obligatorio");
    }

    /**
     * La base de datos rechazó una escritura por una restricción (por ejemplo, un valor
     * repetido en una columna UNIQUE).
     *
     * <p>Es una <b>red de seguridad</b> para una carrera: si dos peticiones
     * {@code /register/verify} del mismo correo llegan a la vez, las dos comprueban que el
     * correo está libre antes de que ninguna lo guarde; la segunda en hacer el INSERT choca
     * con el UNIQUE de {@code users.email}. Hoy ese es el único UNIQUE de la base de datos,
     * por eso se responde {@code EMAIL_TAKEN}; si se añaden más, habrá que distinguirlos.</p>
     *
     * @param ex excepción de Spring por violación de una restricción de la base de datos.
     * @return 409 {@code EMAIL_TAKEN}.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("EMAIL_TAKEN", "Ya existe una cuenta con ese correo"));
    }

    /**
     * Red de seguridad: cualquier excepción no prevista acaba aquí como 500.
     *
     * <p>Se registra en el log para poder depurar, pero **nunca** se devuelve el detalle
     * interno al cliente (podría filtrar información).</p>
     *
     * @param ex la excepción inesperada.
     * @return 500 {@code INTERNAL_ERROR} con un mensaje genérico.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        // log.error deja en consola el tipo y el mensaje del fallo, sin datos sensibles:
        // las contraseñas y los códigos nunca se meten en el mensaje de una excepción.
        log.error("Error no controlado en el backend", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("INTERNAL_ERROR", "Error interno del servidor"));
    }

    /**
     * Atajo para construir un 400 {@code VALIDATION_ERROR}.
     *
     * @param message explicación en español del fallo.
     * @return respuesta 400 con el JSON de error.
     */
    private ResponseEntity<ErrorResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse("VALIDATION_ERROR", message));
    }

}
