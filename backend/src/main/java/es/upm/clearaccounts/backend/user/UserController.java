package es.upm.clearaccounts.backend.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas de {@code /api/me}: {@code GET} (la app lo llama al arrancar con una sesión
 * guardada para comprobar que el token sigue valiendo y refrescar el perfil) y {@code PUT}
 * (editar nombre y avatar).
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Usuario")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Devuelve el usuario del token (200). Sin token válido no se llega aquí: los filtros
     * de seguridad responden 401 antes.
     *
     * @param jwt token ya validado por Spring Security.
     * @return datos públicos del usuario.
     */
    @Operation(summary = "Datos del usuario de la sesión")
    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getById(CurrentUser.id(jwt));
    }

    /**
     * Actualiza el nombre y el avatar del usuario del token (200).
     *
     * @param jwt     token ya validado por Spring Security.
     * @param request nuevo nombre y avatar opcional.
     * @return datos públicos actualizados.
     */
    @Operation(summary = "Actualizar el perfil del usuario de la sesión")
    @PutMapping("/me")
    public UserDto updateMe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateMeRequest request) {
        return userService.updateMe(CurrentUser.id(jwt), request);
    }

}
