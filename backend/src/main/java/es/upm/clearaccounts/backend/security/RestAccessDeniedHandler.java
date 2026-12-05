package es.upm.clearaccounts.backend.security;

import java.io.IOException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Responde 403 en el formato de error del contrato cuando el usuario está autenticado pero
 * no tiene permiso.
 *
 * <p>Hoy no usamos roles, así que en la práctica casi nunca se llega aquí; existe para que
 * cualquier denegación que ocurra en los filtros de Spring Security también salga como
 * {@code {"error":"FORBIDDEN","message":"..."}} y no como una página de error.</p>
 *
 * <p>No se confunde con los 403 <b>de negocio</b> ({@code NOT_MEMBER}, {@code NOT_CREATOR}):
 * esos los lanza el servicio con {@code ApiException} y los convierte el
 * {@code GlobalExceptionHandler}.</p>
 */
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    /**
     * Escribe la respuesta 403 con el JSON del contrato.
     *
     * @param request               petición denegada.
     * @param response              respuesta HTTP que se rellena aquí.
     * @param accessDeniedException motivo de la denegación (no se muestra al cliente).
     * @throws IOException si no se puede escribir la respuesta.
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"error\":\"FORBIDDEN\",\"message\":\"No tienes permiso para hacer esto\"}");
    }

}
