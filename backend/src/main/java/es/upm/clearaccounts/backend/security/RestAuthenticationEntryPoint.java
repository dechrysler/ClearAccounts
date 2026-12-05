package es.upm.clearaccounts.backend.security;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Responde 401 en el formato de error del contrato cuando falta el token, es inválido o ha
 * caducado.
 *
 * <p><b>¿Por qué no lo hace {@code GlobalExceptionHandler}?</b> Porque Spring Security
 * comprueba la autenticación en unos <b>filtros</b> que se ejecutan <b>antes</b> de los
 * controladores. Esas comprobaciones no lanzan excepciones que lleguen al
 * {@code @RestControllerAdvice}; llaman directamente a un
 * {@link AuthenticationEntryPoint}. Si no pusiéramos este, Spring devolvería una respuesta
 * vacía o con otro formato, y la app no podría leer {@code {"error": "UNAUTHORIZED"}}.</p>
 *
 * <p>Se usa en dos sitios (ver {@link SecurityConfig}): en {@code exceptionHandling} (para
 * las peticiones sin token) y en {@code oauth2ResourceServer} (para un JWT caducado o
 * manipulado).</p>
 */
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    /**
     * Escribe la respuesta 401 con el JSON del contrato.
     *
     * @param request       petición que no está autenticada.
     * @param response      respuesta HTTP que se rellena aquí.
     * @param authException excepción de seguridad (no se muestra al cliente).
     * @throws IOException si no se puede escribir la respuesta.
     */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        // El charset es importante: el mensaje lleva tildes.
        response.setContentType("application/json;charset=UTF-8");
        // Se escribe el JSON a mano para no depender de ningún conversor de Jackson en los
        // filtros, que se ejecutan fuera de la capa de controladores.
        response.getWriter().write(
                "{\"error\":\"UNAUTHORIZED\",\"message\":\"Debes iniciar sesión para hacer esto\"}");
    }

}
