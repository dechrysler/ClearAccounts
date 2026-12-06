package es.upm.clearaccounts.backend.common;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * {@code GET /api/health}: comprueba de un vistazo que el backend está arrancado (desde el
 * navegador, la app o los tests).
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Estado")
public class HealthController {

    /**
     * Responde {@code {"status":"ok"}} con 200.
     *
     * @return mapa que Spring convierte en JSON.
     */
    @Operation(summary = "Estado del servidor")
    @SecurityRequirements
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

}
