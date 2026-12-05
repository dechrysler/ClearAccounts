package es.upm.clearaccounts.backend.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test del {@link HealthController}.
 *
 * <p>Comprueba, sin arrancar el servidor entero ni necesitar PostgreSQL, que
 * {@code GET /api/health} responde 200 y devuelve {@code status = ok}. Es el
 * test más básico del backend y sirve para detectar que la configuración web
 * (controladores, JSON) funciona.</p>
 */
// @WebMvcTest arranca SOLO la parte web de Spring (controladores y MockMvc),
// no la base de datos ni los servicios. Por eso este test no necesita Docker
// ni PostgreSQL y puede correr en cualquier máquina o en la CI.
@WebMvcTest(HealthController.class)
class HealthControllerTest {

	/**
	 * MockMvc es un "cliente HTTP falso": simula peticiones al controlador sin
	 * abrir un puerto de red real. Spring lo inyecta automáticamente gracias a
	 * {@code @WebMvcTest}.
	 */
	@Autowired
	private MockMvc mockMvc;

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

}
