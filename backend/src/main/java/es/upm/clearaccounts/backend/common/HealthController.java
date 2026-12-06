package es.upm.clearaccounts.backend.common;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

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
 *
 * <p><b>Anotaciones de Swagger:</b> {@code @Tag} agrupa el endpoint en la página de Swagger
 * UI, {@code @Operation} le pone título y explicación, {@code @ApiResponse} documenta cada
 * código HTTP y {@code @SecurityRequirements} (vacío) dice «este endpoint es público» para
 * que no se le pinte el candado. No cambian el comportamiento: springdoc solo las lee para
 * escribir el documento OpenAPI.</p>
 */
// @RestController marca la clase como controlador web y, además, hace que lo que devuelvan
// sus métodos se escriba directamente en el cuerpo de la respuesta HTTP (en este caso, JSON).
@RestController
// @RequestMapping("/api") pone el prefijo "/api" a todas las rutas de esta clase.
// Así, el método de abajo responde en "/api/health" y no en "/health".
@RequestMapping("/api")
// @Tag: nombre del grupo con el que este endpoint aparece en Swagger UI.
@Tag(name = "Estado", description = "Comprobación de que el servidor está arrancado")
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
    // @Operation: resumen y explicación que se ven en Swagger UI.
    @Operation(summary = "Estado del servidor",
            description = "Devuelve {\"status\":\"ok\"} si el backend está arrancado. "
                    + "Es público: no necesita token.")
    // @ApiResponse: un código HTTP del contrato, con su descripción y un ejemplo real.
    // Como la respuesta no es un record (es un Map), el ejemplo se escribe como texto JSON.
    @ApiResponse(responseCode = "200", description = "El servidor está vivo",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(type = "object", description = "Objeto con una sola clave",
                            example = "{\"status\":\"ok\"}"),
                    examples = @ExampleObject(name = "ok", summary = "Servidor arrancado",
                            value = "{\"status\":\"ok\"}")))
    // @SecurityRequirements vacío = endpoint público: Swagger no le pone candado.
    // (La regla real está en SecurityConfig; esto solo afecta a la documentación.)
    @SecurityRequirements
    // @GetMapping("/health") asocia las peticiones HTTP GET a la ruta "/api/health"
    // (el "/api" viene del @RequestMapping de la clase).
    @GetMapping("/health")
    public Map<String, String> health() {
        // Map.of crea un mapa inmutable con una entrada: {"status": "ok"}.
        return Map.of("status", "ok");
    }

}
