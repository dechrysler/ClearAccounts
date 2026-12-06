package es.upm.clearaccounts.backend.common;

/**
 * Cuerpo JSON de cualquier error: {@code {"error": "CODIGO", "message": "texto"}}
 * (docs/modelo-datos-y-api.md §6), para que la app los lea todos igual.
 *
 * @param error   código corto y estable que interpreta la app.
 * @param message texto en español que se puede enseñar al usuario.
 */
public record ErrorResponse(String error, String message) {

    /**
     * El 401 de «no hay sesión válida». Es el mismo en los filtros de seguridad
     * ({@code SecurityConfig}) y en los servicios ({@code UserService}), para que la app
     * reciba siempre el mismo texto.
     */
    public static final ErrorResponse UNAUTHORIZED =
            new ErrorResponse("UNAUTHORIZED", "Debes iniciar sesión para hacer esto");

}
