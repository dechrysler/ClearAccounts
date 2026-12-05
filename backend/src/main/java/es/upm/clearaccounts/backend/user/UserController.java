package es.upm.clearaccounts.backend.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.ErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Controlador de {@code GET /api/me}: devuelve el usuario de la sesión actual.
 *
 * <p>Es el endpoint que usa la app al arrancar con una sesión guardada para comprobar que
 * el token sigue valiendo y refrescar los datos del perfil. No recibe ningún parámetro:
 * el usuario se identifica con la cabecera {@code Authorization: Bearer <jwt>}, que Spring
 * Security ya validó en su cadena de filtros.</p>
 *
 * <p><b>Anotaciones de Swagger:</b> {@code @Tag} agrupa el endpoint, {@code @Operation} y
 * {@code @ApiResponse} lo documentan y {@code @SecurityRequirement} le pinta el candado con
 * el esquema {@code bearerAuth} definido en {@code OpenApiConfig}. {@code @Parameter(hidden
 * = true)} oculta el argumento {@code jwt}: no lo manda el cliente, lo rellena Spring
 * Security a partir de la cabecera.</p>
 */
// @RestController = @Controller + @ResponseBody: las respuestas se escriben como JSON.
@RestController
// @RequestMapping("/api") prefija todas las rutas de esta clase con /api.
@RequestMapping("/api")
// @Tag: grupo con el que aparece en Swagger UI.
@Tag(name = "Usuario", description = "Datos del usuario de la sesión")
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
    @Operation(summary = "Datos del usuario de la sesión",
            description = "Devuelve el usuario del JWT (`sub`). Es el endpoint que usa la app "
                    + "al arrancar para comprobar que el token sigue valiendo. "
                    + "**Requiere token:** pulsa «Authorize» y pega el JWT.")
    // @SecurityRequirement: nombre del esquema declarado en OpenApiConfig (botón «Authorize»).
    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Datos del usuario autenticado",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = UserDto.class),
                            examples = @ExampleObject(name = "usuario",
                                    value = "{\"id\":7,\"name\":\"Ana\","
                                            + "\"email\":\"ana@example.com\","
                                            + "\"avatarUrl\":\"images/3fa1c2.jpg\","
                                            + "\"updatedAt\":1765000000000}"))),
            @ApiResponse(responseCode = "401", description = "Falta el token, no es un JWT válido, "
                    + "ha caducado o el usuario ya no existe",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "sinToken",
                                    value = "{\"error\":\"UNAUTHORIZED\","
                                            + "\"message\":\"Debes iniciar sesión para hacer esto\"}")))
    })
    // @GetMapping("/me") asocia las peticiones GET /api/me a este método.
    @GetMapping("/me")
    // @Parameter(hidden = true): no lo documenta como parámetro de la petición, porque no
    // viaja en la URL ni en el cuerpo: lo pone Spring Security a partir del token.
    public UserDto me(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        // getSubject() devuelve el claim "sub"; lo firmamos con el id del usuario.
        return userService.getById(Long.parseLong(jwt.getSubject()));
    }

}
