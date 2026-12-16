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
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Convierte las excepciones que salen de los controladores en el JSON de error del
 * contrato ({@link ErrorResponse}), para que la app nunca reciba una página HTML ni otro
 * formato.
 *
 * <p>Los 401/403 de los filtros de seguridad no pasan por aquí: los escribe
 * {@code SecurityConfig}.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Errores previstos lanzados por los servicios: usa su estado y su código.
     *
     * @param ex error de negocio.
     * @return respuesta con el estado y el código de la excepción.
     */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
        return error(ex.getStatus(), ex.getCode(), ex.getMessage());
    }

    /**
     * Un campo del cuerpo no cumple sus anotaciones ({@code @NotBlank}, {@code @Email}…):
     * 400 con el primer campo que falla, como {@code "campo: explicación"}.
     *
     * @param ex fallo de {@code @Valid}.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .orElse("Datos no válidos");
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    /**
     * El cuerpo no es un JSON válido.
     *
     * @param ex error de lectura del cuerpo.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "JSON mal formado");
    }

    /**
     * Un parámetro de la URL no tiene el tipo esperado (p. ej. {@code ?since=abc}).
     *
     * @param ex error de conversión del parámetro.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getName() + ": valor no válido");
    }

    /**
     * Falta un parámetro obligatorio de la URL.
     *
     * @param ex parámetro que falta.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getParameterName() + ": es obligatorio");
    }

    /**
     * Falta una parte obligatoria en una petición multipart (p. ej. el campo {@code file}).
     *
     * @param ex parte que falta.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getRequestPartName() + ": es obligatorio");
    }

    /**
     * El archivo subido supera el límite configurado (5 MB).
     *
     * @param ex exceso de tamaño multipart.
     * @return 413 {@code PAYLOAD_TOO_LARGE}.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        return error(HttpStatus.CONTENT_TOO_LARGE, "PAYLOAD_TOO_LARGE",
                "La imagen supera el tamaño máximo permitido (5 MB)");
    }

    /**
     * Error al leer una petición multipart mal formada.
     *
     * @param ex fallo multipart.
     * @return 400 {@code VALIDATION_ERROR}.
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipart(MultipartException ex) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Petición multipart no válida");
    }

    /**
     * La ruta no existe.
     *
     * @param ex ruta sin controlador.
     * @return 404 {@code NOT_FOUND}.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException ex) {
        return error(HttpStatus.NOT_FOUND, "NOT_FOUND", "Recurso no encontrado");
    }

    /**
     * La ruta existe pero no con ese método HTTP (p. ej. {@code DELETE /api/me}).
     *
     * @param ex método no admitido.
     * @return 405 {@code METHOD_NOT_ALLOWED}.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "Método HTTP no permitido");
    }

    /**
     * El cuerpo no viene como JSON: es un fallo del cliente (415), no un error interno.
     *
     * @param ex tipo de contenido no admitido.
     * @return 415 {@code UNSUPPORTED_MEDIA_TYPE}.
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return error(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "El cuerpo debe ser JSON (Content-Type: application/json)");
    }

    /**
     * La base de datos rechazó una escritura por una restricción (un UNIQUE, una clave
     * ajena…). Es una red de seguridad genérica: cada servicio traduce a su código
     * concreto los casos que conoce (p. ej. {@code AuthService.verify} → {@code EMAIL_TAKEN}).
     *
     * @param ex restricción violada.
     * @return 409 {@code CONFLICT}.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return error(HttpStatus.CONFLICT, "CONFLICT", "El dato ya existe o entra en conflicto con otro");
    }

    /**
     * Cualquier otra excepción: se registra en el log y se responde un 500 sin detalles
     * internos (podrían filtrar información).
     *
     * @param ex excepción no prevista.
     * @return 500 {@code INTERNAL_ERROR}.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Error no controlado en el backend", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Error interno del servidor");
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(code, message));
    }

}
