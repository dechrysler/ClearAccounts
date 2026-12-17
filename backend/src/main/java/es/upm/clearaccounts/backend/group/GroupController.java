package es.upm.clearaccounts.backend.group;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import es.upm.clearaccounts.backend.common.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas de {@code /api/groups} (docs/modelo-datos-y-api.md §5): crear, editar y unirse a
 * grupos mediante código de invitación de 6 dígitos.
 */
@RestController
@RequestMapping("/api/groups")
@Tag(name = "Grupos")
public class GroupController {

    private final GroupService groupService;

    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    /**
     * Crea un grupo nuevo y añade al creador como primer miembro (201).
     *
     * @param jwt     token del usuario autenticado.
     * @param request nombre, tipo e imagen opcional.
     * @return grupo creado con su código de invitación.
     */
    @Operation(summary = "Crear un grupo")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroupDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GroupRequest request) {
        return groupService.create(CurrentUser.id(jwt), request);
    }

    /**
     * Edita un grupo existente (200). Pueden modificarlo el creador y el copropietario.
     *
     * @param jwt     token del usuario autenticado.
     * @param id      id del grupo.
     * @param request nuevos datos del grupo.
     * @return grupo actualizado.
     */
    @Operation(summary = "Editar un grupo")
    @PutMapping("/{id}")
    public GroupDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody GroupRequest request) {
        return groupService.update(CurrentUser.id(jwt), id, request);
    }

    /**
     * Nombra, cambia o quita al copropietario del grupo (200). Solo lo hace el creador.
     *
     * @param jwt     token del usuario autenticado.
     * @param id      id del grupo.
     * @param request id del copropietario o {@code null} para quitarlo.
     * @return grupo actualizado.
     */
    @Operation(summary = "Nombrar o quitar al copropietario de un grupo")
    @PutMapping("/{id}/co-owner")
    public GroupDto setCoOwner(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @RequestBody CoOwnerRequest request) {
        return groupService.setCoOwner(CurrentUser.id(jwt), id, request);
    }

    /**
     * Une al usuario autenticado al grupo con el código de 6 dígitos (200). Si ya era miembro,
     * devuelve el grupo sin error.
     *
     * @param jwt     token del usuario autenticado.
     * @param request código de invitación.
     * @return grupo al que se ha unido.
     */
    @Operation(summary = "Unirse a un grupo con código de invitación")
    @PostMapping("/join")
    public GroupDto join(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody JoinGroupRequest request) {
        return groupService.join(CurrentUser.id(jwt), request);
    }

}
