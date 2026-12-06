package es.upm.clearaccounts.backend.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import es.upm.clearaccounts.backend.security.SecurityConfig;
import es.upm.clearaccounts.backend.user.UserRepository;

/**
 * Test del {@link HealthController}.
 *
 * <p>Comprueba, sin arrancar el servidor entero ni necesitar PostgreSQL, que
 * {@code GET /api/health} responde 200 y devuelve {@code status = ok} <b>sin token</b>
 * (es una ruta pública en la configuración de seguridad). Es el test más básico del backend
 * y sirve para detectar que la configuración web funciona.</p>
 */
// @WebMvcTest arranca SOLO la parte web de Spring (controladores y MockMvc),
// no la base de datos ni los servicios. Por eso este test no necesita Docker
// ni PostgreSQL y puede correr en cualquier máquina o en la CI.
@WebMvcTest(HealthController.class)
// @Import trae la cadena de filtros real: así se demuestra que /api/health es pública.
@Import(SecurityConfig.class)
class HealthControllerTest {

    /**
     * MockMvc es un "cliente HTTP falso": simula peticiones al controlador sin
     * abrir un puerto de red real. Spring lo inyecta automáticamente gracias a
     * {@code @WebMvcTest}.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * Repositorio de usuarios falso: SecurityConfig lo necesita para construir el
     * UserDetailsService del login, aunque este test no haga login.
     */
    @MockitoBean
    private UserRepository userRepository;

    /**
     * Verificador de JWT falso: la cadena de filtros exige un JwtDecoder para arrancar. Al
     * mockearlo, el test sigue sin necesitar claves ni base de datos.
     */
    @MockitoBean
    private JwtDecoder jwtDecoder;

    /**
     * Llama a {@code GET /api/health} y comprueba la respuesta.
     *
     * @throws Exception si la petición simulada falla (MockMvc lo declara así).
     */
    @Test
    void healthReturnsOk() throws Exception {
        mockMvc.perform(get("/api/health"))
                // Código HTTP esperado: 200 OK.
                .andExpect(status().isOk())
                // En el JSON de respuesta, la propiedad "status" debe valer "ok".
                .andExpect(jsonPath("$.status").value("ok"));
    }

    /**
     * {@code GET /v3/api-docs} (el JSON de OpenAPI que genera springdoc) es público.
     *
     * <p>Lo que se comprueba es la regla de {@link SecurityConfig}: si la seguridad
     * bloqueara la ruta, respondería 401 {@code UNAUTHORIZED}. En este recorte web
     * springdoc no se carga (no forma parte de las auto-configuraciones de
     * {@code @WebMvcTest}), así que no hay controlador que atienda la ruta y se llega al
     * final: 404 {@code NOT_FOUND}. Ese 404 —y no un 401— demuestra que el filtro la dejó
     * pasar. La Swagger UI completa se comprueba a mano contra el servidor arrancado.</p>
     *
     * @throws Exception si la petición simulada falla (MockMvc lo declara así).
     */
    @Test
    void apiDocsWithoutTokenIsNotBlockedBySecurity() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

}
