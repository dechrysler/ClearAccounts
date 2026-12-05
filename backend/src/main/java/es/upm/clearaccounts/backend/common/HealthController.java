package es.upm.clearaccounts.backend.common;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador de estado del servidor ("health check").
 *
 * <p>Expone {@code GET /api/health}, que devuelve {@code {"status":"ok"}}. Sirve para
 * comprobar de un vistazo que el backend está arrancado y respondiendo, tanto desde un
 * navegador como desde la app o desde los tests. Es el endpoint más sencillo del proyecto
 * y por eso se usa como primera prueba de que todo está bien configurado.</p>
 *
 * <p>Está en el paquete {@code common} porque no pertenece a ninguna funcionalidad concreta
 * (ni usuarios, ni gastos, ni grupos): es una utilidad compartida.</p>
 */
// @RestController marca la clase como controlador web y, además, hace que lo que devuelvan
// sus métodos se escriba directamente en el cuerpo de la respuesta HTTP (en este caso, JSON).
@RestController
// @RequestMapping("/api") pone el prefijo "/api" a todas las rutas de esta clase.
// Así, el método de abajo responde en "/api/health" y no en "/health".
@RequestMapping("/api")
public class HealthController {

	/**
	 * Responde a {@code GET /api/health} con el estado del servidor.
	 *
	 * <p>Devuelve un {@link Map} con una sola clave. Spring lo convierte automáticamente a
	 * JSON usando Jackson, así que el cliente recibe {@code {"status":"ok"}} y un código
	 * HTTP 200 (el valor por defecto cuando todo va bien).</p>
	 *
	 * @return un mapa {@code {"status": "ok"}} que Spring serializa como JSON.
	 */
	// @GetMapping("/health") asocia las peticiones HTTP GET a la ruta "/api/health"
	// (el "/api" viene del @RequestMapping de la clase).
	@GetMapping("/health")
	public Map<String, String> health() {
		// Map.of crea un mapa inmutable con una entrada: {"status": "ok"}.
		return Map.of("status", "ok");
	}

}
