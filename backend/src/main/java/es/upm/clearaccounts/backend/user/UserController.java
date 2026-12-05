package es.upm.clearaccounts.backend.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador de {@code GET /api/me}: devuelve el usuario de la sesión actual.
 *
 * <p>Es el endpoint que usa la app al arrancar con una sesión guardada para comprobar que
 * el token sigue valiendo y refrescar los datos del perfil. No recibe ningún parámetro:
 * el usuario se identifica con la cabecera {@code Authorization: Bearer <jwt>}, que Spring
 * Security ya validó en su cadena de filtros.</p>
 */
// @RestController = @Controller + @ResponseBody: las respuestas se escriben como JSON.
@RestController
// @RequestMapping("/api") prefija todas las rutas de esta clase con /api.
@RequestMapping("/api")
public class UserController {

    private final UserService userService;

    /**
     * Inyecta el servicio de usuarios.
     *
     * @param userService reglas de negocio sobre usuarios.
     */
    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Responde a {@code GET /api/me} con los datos del usuario autenticado.
     *
     * <p>{@code @AuthenticationPrincipal} recoge el objeto que Spring Security guardó como
     * "principal" de la petición. Con {@code oauth2ResourceServer} ese principal es el
     * {@link Jwt} ya verificado. El id del usuario va en el claim {@code sub} (un texto),
     * así que se convierte a {@code Long}.</p>
     *
     * <p>Si el token falta, está manipulado o ha caducado, ni siquiera se llega aquí: los
     * filtros de seguridad responden 401 {@code UNAUTHORIZED} con el JSON del contrato.</p>
     *
     * @param jwt token ya validado por Spring Security.
     * @return los datos públicos del usuario (200).
     */
    // @GetMapping("/me") asocia las peticiones GET /api/me a este método.
    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        // getSubject() devuelve el claim "sub"; lo firmamos con el id del usuario.
        return userService.getById(Long.parseLong(jwt.getSubject()));
    }

}
