package es.upm.clearaccounts.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controlador HTTP de la autenticación: registro con código, login y logout.
 *
 * <p>Solo se ocupa de la parte web: leer el JSON, validarlo con {@code @Valid}, llamar al
 * {@link AuthService} y elegir el código HTTP. Toda la lógica (hashes, códigos,
 * transacciones y firma de JWT) vive en el servicio.</p>
 *
 * <p>Rutas (docs/modelo-datos-y-api.md §5):</p>
 * <ul>
 *   <li>{@code POST /api/auth/register} → 202, envía el código;</li>
 *   <li>{@code POST /api/auth/register/verify} → 201, crea la cuenta y devuelve un JWT;</li>
 *   <li>{@code POST /api/auth/register/resend} → 202, reenvía el código;</li>
 *   <li>{@code POST /api/auth/login} → 200, devuelve un JWT;</li>
 *   <li>{@code POST /api/auth/logout} → 204, sin efecto en el servidor (el JWT no se
 *       guarda, así que no hay nada que borrar).</li>
 * </ul>
 *
 * <p><b>Sobre las anotaciones de Swagger:</b> springdoc lee {@code @Tag}, {@code @Operation}
 * y {@code @ApiResponse} para escribir el documento OpenAPI (el JSON de
 * {@code /v3/api-docs} y la página {@code /swagger-ui.html}). No ejecutan nada: el
 * comportamiento lo deciden las anotaciones de Spring ({@code @PostMapping},
 * {@code @ResponseStatus}…) y el servicio. El contrato sigue siendo
 * {@code docs/modelo-datos-y-api.md} §5 y §6.</p>
 */
@RestController
@RequestMapping("/api/auth")
// @Tag: agrupa estos endpoints bajo «Autenticación» en Swagger UI.
@Tag(name = "Autenticación", description = "Registro con código por correo, login y logout")
public class AuthController {

    private final AuthService authService;

    /**
     * Inyecta el servicio de autenticación.
     *
     * @param authService reglas de negocio de registro y login.
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Primer paso del registro: guarda la solicitud y envía un código al correo.
     *
     * @param request nombre, correo y contraseña.
     * @return 202 con el mensaje "Te hemos enviado un código a tu correo".
     */
    @Operation(summary = "Registro, paso 1: pedir el código",
            description = "Guarda la solicitud en `pending_registrations` y envía un código de "
                    + "6 dígitos al correo (en local, a Mailpit: http://localhost:8025). "
                    + "Todavía NO crea la cuenta: eso pasa en `/api/auth/register/verify`. "
                    + "Si ya había un registro pendiente para ese correo, lo sustituye y empieza de "
                    + "cero (intentos y reenvíos a 0), pero solo si han pasado 60 s desde el último "
                    + "correo; si no, 429. Es público: no necesita token.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Solicitud aceptada y código enviado",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = MessageResponse.class),
                            examples = @ExampleObject(name = "aceptado",
                                    value = "{\"message\":\"Te hemos enviado un código a tu correo\"}"))),
            @ApiResponse(responseCode = "400", description = "Algún campo no es válido "
                    + "(nombre 2-40, correo válido, contraseña de 8 a 72 caracteres y como máximo 72 bytes)",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "validacion",
                                            summary = "Correo con formato incorrecto",
                                            value = "{\"error\":\"VALIDATION_ERROR\","
                                                    + "\"message\":\"email: El correo no es válido\"}"),
                                    @ExampleObject(name = "contrasenaDemasiadoLarga",
                                            summary = "Contraseña de más de 72 bytes (p. ej. 72 ñ)",
                                            value = "{\"error\":\"VALIDATION_ERROR\","
                                                    + "\"message\":\"passwordWithinBcryptLimit: La contraseña es "
                                                    + "demasiado larga: como máximo 72 bytes (la ñ y las tildes "
                                                    + "ocupan 2 bytes)\"}")
                            })),
            @ApiResponse(responseCode = "409", description = "Ese correo ya tiene una cuenta",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "correoOcupado",
                                    value = "{\"error\":\"EMAIL_TAKEN\","
                                            + "\"message\":\"Ya existe una cuenta con ese correo\"}"))),
            @ApiResponse(responseCode = "429", description = "Ya había un registro pendiente para ese correo "
                    + "y no han pasado 60 s desde el último correo",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "demasiadasPeticiones",
                                    value = "{\"error\":\"TOO_MANY_REQUESTS\","
                                            + "\"message\":\"Espera 42 segundos antes de pedir otro código\"}")))
    })
    // @SecurityRequirements vacío = endpoint público en la documentación (sin candado).
    @SecurityRequirements
    // @PostMapping("/register") asocia POST /api/auth/register (con el prefijo de la clase).
    @PostMapping("/register")
    // @ResponseStatus(ACCEPTED) = 202: la petición se ha aceptado, pero el registro no ha
    // terminado (falta confirmar el código). Sin esta anotación, el código sería 200.
    @ResponseStatus(HttpStatus.ACCEPTED)
    // @Valid hace que Spring compruebe las anotaciones del record (@NotBlank, @Email…) antes
    // de entrar; si falla, lanza MethodArgumentNotValidException → 400 VALIDATION_ERROR.
    // @RequestBody le dice que el argumento viene del cuerpo JSON, no de la URL.
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /**
     * Segundo paso del registro: valida el código y la contraseña, crea la cuenta y devuelve
     * un JWT.
     *
     * @param request correo, código de 6 dígitos y contraseña usada en el registro.
     * @return 201 con el token y los datos del usuario.
     */
    @Operation(summary = "Registro, paso 2: confirmar el código",
            description = "Comprueba el código de 6 dígitos y la contraseña, que debe ser la MISMA "
                    + "que se envió en `/api/auth/register` (la app la guarda en memoria entre las dos "
                    + "pantallas). Si todo es correcto y no han pasado 5 minutos, crea el usuario y "
                    + "devuelve 201 con el JWT (`token`) y el usuario. Si el código es correcto pero la "
                    + "contraseña no, borra el registro pendiente y responde 400 `REGISTRATION_MISMATCH` "
                    + "(defensa contra el secuestro previo de la cuenta). Es público: no necesita token.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Cuenta creada; incluye el JWT",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class),
                            examples = @ExampleObject(name = "cuentaCreada",
                                    value = "{\"token\":\"eyJhbGciOiJIUzI1NiJ9.…\","
                                            + "\"user\":{\"id\":7,\"name\":\"Ana\","
                                            + "\"email\":\"ana@example.com\",\"avatarUrl\":null,"
                                            + "\"updatedAt\":1765000000000}}"))),
            @ApiResponse(responseCode = "400", description = "Código incorrecto (el mensaje dice cuántos "
                    + "intentos quedan), código caducado, sin registro pendiente, 5 intentos agotados, "
                    + "o contraseña distinta a la del registro",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "codigoIncorrecto",
                                            summary = "El código no coincide",
                                            value = "{\"error\":\"WRONG_CODE\","
                                                    + "\"message\":\"Código incorrecto. Te quedan 4 intentos\"}"),
                                    @ExampleObject(name = "codigoCaducado",
                                            summary = "Caducado, sin registro pendiente o intentos agotados",
                                            value = "{\"error\":\"CODE_EXPIRED\","
                                                    + "\"message\":\"El código ha caducado. Vuelve a registrarte "
                                                    + "o pide otro código\"}"),
                                    @ExampleObject(name = "contrasenaDistinta",
                                            summary = "La contraseña no coincide con la del registro",
                                            value = "{\"error\":\"REGISTRATION_MISMATCH\","
                                                    + "\"message\":\"Los datos no coinciden con el registro pendiente. "
                                                    + "Vuelve a registrarte\"}")
                            })),
            @ApiResponse(responseCode = "409", description = "El correo se registró mientras tanto",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "correoOcupado",
                                    value = "{\"error\":\"EMAIL_TAKEN\","
                                            + "\"message\":\"Ya existe una cuenta con ese correo\"}")))
    })
    @SecurityRequirements
    @PostMapping("/register/verify")
    // 201 Created: aquí sí se ha creado un recurso nuevo (el usuario).
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse verify(@Valid @RequestBody VerifyRequest request) {
        return authService.verify(request);
    }

    /**
     * Reenvía el código a un registro pendiente.
     *
     * @param request correo.
     * @return 202 con un mensaje.
     */
    @Operation(summary = "Registro, paso 1b: reenviar el código",
            description = "Genera un código nuevo para un registro pendiente, reinicia la caducidad "
                    + "a 5 minutos y envía otro correo. NO reinicia el contador de intentos fallidos. "
                    + "Máximo 3 reenvíos por registro pendiente (el 4.º borra la pendiente: 400 "
                    + "`CODE_EXPIRED`); mínimo 60 s entre envíos (si no, 429). "
                    + "Requiere haber llamado antes a `/api/auth/register`. Es público: no necesita token.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Código nuevo enviado",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = MessageResponse.class),
                            examples = @ExampleObject(name = "aceptado",
                                    value = "{\"message\":\"Te hemos enviado un nuevo código a tu correo\"}"))),
            @ApiResponse(responseCode = "400", description = "El correo no es válido, no hay ningún "
                    + "registro pendiente para ese correo, o se superaron los 3 reenvíos máximos",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "validacion",
                                            summary = "Correo con formato incorrecto",
                                            value = "{\"error\":\"VALIDATION_ERROR\","
                                                    + "\"message\":\"email: El correo no es válido\"}"),
                                    @ExampleObject(name = "sinRegistroPendiente",
                                            summary = "Nunca se llamó a /register con ese correo",
                                            value = "{\"error\":\"CODE_EXPIRED\","
                                                    + "\"message\":\"No hay ningún registro pendiente para ese "
                                                    + "correo. Regístrate primero\"}"),
                                    @ExampleObject(name = "maxReenvios",
                                            summary = "Máximo 3 reenvíos superados",
                                            value = "{\"error\":\"CODE_EXPIRED\","
                                                    + "\"message\":\"Has pedido demasiados códigos. Vuelve a registrarte\"}")
                            })),
            @ApiResponse(responseCode = "429", description = "No han pasado 60 s desde el último envío a ese correo",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "demasiadasPeticiones",
                                    value = "{\"error\":\"TOO_MANY_REQUESTS\","
                                            + "\"message\":\"Espera 42 segundos antes de pedir otro código\"}")))
    })
    @SecurityRequirements
    @PostMapping("/register/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resend(@Valid @RequestBody ResendCodeRequest request) {
        return authService.resend(request);
    }

    /**
     * Inicia sesión y devuelve un JWT.
     *
     * @param request correo y contraseña.
     * @return 200 con el token y los datos del usuario.
     */
    @Operation(summary = "Iniciar sesión",
            description = "Comprueba correo y contraseña con BCrypt y devuelve 200 con un JWT "
                    + "nuevo (30 días) y el usuario. Si falla cualquiera de los dos, responde "
                    + "siempre el mismo 401 para no revelar qué correos existen. "
                    + "El cuerpo debe ser JSON (Content-Type: application/json); "
                    + "otros tipos responden 415. Es público: no necesita token.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Credenciales correctas; incluye el JWT",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AuthResponse.class),
                            examples = @ExampleObject(name = "sesionIniciada",
                                    value = "{\"token\":\"eyJhbGciOiJIUzI1NiJ9.…\","
                                            + "\"user\":{\"id\":7,\"name\":\"Ana\","
                                            + "\"email\":\"ana@example.com\",\"avatarUrl\":null,"
                                            + "\"updatedAt\":1765000000000}}"))),
            @ApiResponse(responseCode = "400", description = "Falta un campo o el correo no tiene "
                    + "formato válido",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "validacion",
                                    value = "{\"error\":\"VALIDATION_ERROR\","
                                            + "\"message\":\"password: La contraseña es obligatoria\"}"))),
            @ApiResponse(responseCode = "401", description = "Correo inexistente o contraseña "
                    + "incorrecta (a propósito no se distingue)",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "credencialesIncorrectas",
                                    value = "{\"error\":\"BAD_CREDENTIALS\","
                                            + "\"message\":\"Correo o contraseña incorrectos\"}"))),
            @ApiResponse(responseCode = "415", description = "El cuerpo no es JSON (Content-Type distinto de application/json)",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "tipoNoSoportado",
                                    value = "{\"error\":\"UNSUPPORTED_MEDIA_TYPE\","
                                            + "\"message\":\"El cuerpo debe ser JSON (Content-Type: application/json)\"}")))
    })
    @SecurityRequirements
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        // Sin @ResponseStatus, Spring responde 200 OK, que es lo que pide el contrato.
        return authService.login(request);
    }

    /**
     * Cierra la sesión: responde 204 pero <b>no hace nada en el servidor</b>.
     *
     * <p>Con JWT no hay sesión guardada que borrar: el token es autoválido y sigue
     * funcionando hasta que caduca su {@code exp} (30 días). La app debe borrar el token de
     * su almacenamiento local; entonces ya no lo enviará más. Limitación consciente: si
     * alguien copiara el token antes del logout, seguiría pudiendo usarlo hasta que caduque.
     * La alternativa sería mantener una "lista negra" de tokens en el servidor, pero
     * perderíamos la ventaja de no guardar estado; no se hace en este proyecto.</p>
     *
     * <p>Esta ruta está protegida: hay que llamarla con un JWT válido, para que el 204
     * signifique "había sesión".</p>
     */
    @Operation(summary = "Cerrar sesión",
            description = "Responde 204 pero no invalida el JWT en el servidor (no hay sesión "
                    + "guardada): la app debe borrar su copia del token. **Requiere token.**")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Sesión cerrada (sin cuerpo)",
                    content = @Content),
            @ApiResponse(responseCode = "401", description = "Falta el token, no es válido o ha caducado",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "sinToken",
                                    value = "{\"error\":\"UNAUTHORIZED\","
                                            + "\"message\":\"Debes iniciar sesión para hacer esto\"}")))
    })
    @PostMapping("/logout")
    // 204 No Content: la operación va bien y, por convenio, no se devuelve cuerpo.
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        // Nada que hacer en el servidor: el JWT no se guarda en ninguna tabla.
    }

}
