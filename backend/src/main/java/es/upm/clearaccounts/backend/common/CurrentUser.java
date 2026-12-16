package es.upm.clearaccounts.backend.common;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Forma única de saber quién hace la petición en un controlador protegido: se recibe el
 * token con {@code @AuthenticationPrincipal Jwt jwt} y se llama a {@link #id(Jwt)}.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /**
     * Devuelve el id del usuario autenticado, que va en el claim {@code sub} del JWT.
     *
     * @param jwt token ya validado por Spring Security.
     * @return id del usuario.
     */
    public static long id(Jwt jwt) {
        // parseLong no puede fallar: el JwtDecoder de SecurityConfig ya rechaza los tokens
        // cuyo sub no es un número.
        return Long.parseLong(jwt.getSubject());
    }

}
