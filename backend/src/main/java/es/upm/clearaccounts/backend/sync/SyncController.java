package es.upm.clearaccounts.backend.sync;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Ruta de sincronización {@code GET /api/sync?since={ms}}
 * (docs/modelo-datos-y-api.md §5 y §5.1).
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Sincronización")
public class SyncController {

    private final SyncService syncService;

    public SyncController(SyncService syncService) {
        this.syncService = syncService;
    }

    /**
     * Devuelve los datos visibles para el usuario modificados desde {@code since} (200).
     * Sin {@code since} se devuelve todo ({@code since = 0}).
     *
     * @param jwt   token del usuario autenticado.
     * @param since última marca de tiempo conocida por la app, en milisegundos.
     * @return la respuesta de sincronización con el {@code serverTime} actual.
     */
    @Operation(summary = "Sincronizar cambios desde una marca de tiempo")
    @GetMapping("/sync")
    public SyncResponse sync(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") long since) {
        return syncService.sync(CurrentUser.id(jwt), since);
    }

}
