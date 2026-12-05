package es.upm.clearaccounts.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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
 */
@RestController
@RequestMapping("/api/auth")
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
     * Segundo paso del registro: valida el código, crea la cuenta y devuelve un JWT.
     *
     * @param request correo y código de 6 dígitos.
     * @return 201 con el token y los datos del usuario.
     */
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
    @PostMapping("/logout")
    // 204 No Content: la operación va bien y, por convenio, no se devuelve cuerpo.
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        // Nada que hacer en el servidor: el JWT no se guarda en ninguna tabla.
    }

}
