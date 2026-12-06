package es.upm.clearaccounts.backend.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * {@code GET /api/me}: la app lo llama al arrancar con una sesión guardada para comprobar
 * que el token sigue valiendo y refrescar el perfil.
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

}
