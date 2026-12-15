package es.upm.clearaccounts.backend.expense;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * Rutas de {@code /api/expenses} (docs/modelo-datos-y-api.md §5): crear, editar y borrar
 * gastos personales y compartidos.
 */
@RestController
@RequestMapping("/api/expenses")
@Tag(name = "Gastos")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    /**
     * Crea un gasto personal o compartido (201).
     *
     * @param jwt     token del usuario autenticado.
     * @param request datos del gasto.
     * @return el gasto creado.
     */
    @Operation(summary = "Crear un gasto")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ExpenseRequest request) {
        return expenseService.create(CurrentUser.id(jwt), request);
    }

    /**
     * Edita un gasto existente (200). Solo el creador puede editarlo y no puede cambiar de grupo.
     *
     * @param jwt     token del usuario autenticado.
     * @param id      id del gasto.
     * @param request nuevos datos del gasto.
     * @return el gasto actualizado.
     */
    @Operation(summary = "Editar un gasto")
    @PutMapping("/{id}")
    public ExpenseDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ExpenseRequest request) {
        return expenseService.update(CurrentUser.id(jwt), id, request);
    }

    /**
     * Borra lógicamente un gasto (204). Solo el creador puede borrarlo.
     *
     * @param jwt token del usuario autenticado.
     * @param id  id del gasto.
     */
    @Operation(summary = "Borrar un gasto")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        expenseService.delete(CurrentUser.id(jwt), id);
    }

}
