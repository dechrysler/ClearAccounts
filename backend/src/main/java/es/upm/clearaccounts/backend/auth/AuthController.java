package es.upm.clearaccounts.backend.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas de {@code /api/auth} (docs/modelo-datos-y-api.md §5). Solo valida el JSON y elige
 * el código HTTP; las reglas están en {@link AuthService}.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticación")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Registro, paso 1: envía el código al correo (202: aún falta confirmarlo).
     *
     * @param request nombre, correo y contraseña.
     * @return mensaje para la app.
     */
    @Operation(summary = "Registro, paso 1: pedir el código")
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /**
     * Registro, paso 2: crea la cuenta y devuelve un JWT (201).
     *
     * @param request correo, código y la misma contraseña del paso 1.
     * @return token y usuario.
     */
    @Operation(summary = "Registro, paso 2: confirmar el código",
            description = "La contraseña debe ser la misma que en /api/auth/register.")
    @SecurityRequirements
    @PostMapping("/register/verify")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse verify(@Valid @RequestBody VerifyRequest request) {
        return authService.verify(request);
    }

    /**
     * Reenvía el código de un registro pendiente (202).
     *
     * @param request correo.
     * @return mensaje para la app.
     */
    @Operation(summary = "Registro: reenviar el código")
    @SecurityRequirements
    @PostMapping("/register/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse resend(@Valid @RequestBody ResendCodeRequest request) {
        return authService.resend(request);
    }

    /**
     * Inicia sesión (200).
     *
     * @param request correo y contraseña.
     * @return token y usuario.
     */
    @Operation(summary = "Iniciar sesión")
    @SecurityRequirements
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /**
     * Cierra la sesión: responde 204 y no hace nada en el servidor, porque el JWT no se
     * guarda en ninguna parte. La app borra su copia; el token seguiría valiendo hasta su
     * {@code exp} si alguien lo hubiera copiado (limitación aceptada).
     */
    @Operation(summary = "Cerrar sesión", description = "No invalida el JWT: la app debe borrar su copia.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
    }

}
