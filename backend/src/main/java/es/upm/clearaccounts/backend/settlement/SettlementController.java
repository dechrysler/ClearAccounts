package es.upm.clearaccounts.backend.settlement;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas de liquidaciones (docs/modelo-datos-y-api.md §5):
 * {@code POST /api/groups/{id}/settlements} y {@code DELETE /api/settlements/{id}}.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Liquidaciones")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    /**
     * Crea una liquidación en un grupo (201).
     *
     * @param jwt     token del usuario autenticado.
     * @param id      id del grupo.
     * @param request datos de la liquidación.
     * @return la liquidación creada.
     */
    @Operation(summary = "Crear una liquidación en un grupo")
    @PostMapping("/groups/{id}/settlements")
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementDto create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody SettlementRequest request) {
        return settlementService.create(CurrentUser.id(jwt), id, request);
    }

    /**
     * Borra lógicamente una liquidación (204). Solo puede hacerlo su creador.
     *
     * @param jwt token del usuario autenticado.
     * @param id  id de la liquidación.
     */
    @Operation(summary = "Borrar una liquidación")
    @DeleteMapping("/settlements/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        settlementService.delete(CurrentUser.id(jwt), id);
    }

}
