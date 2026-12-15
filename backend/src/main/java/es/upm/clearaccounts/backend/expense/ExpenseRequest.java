package es.upm.clearaccounts.backend.expense;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de {@code POST /api/expenses} y {@code PUT /api/expenses/{id}}
 * (docs/modelo-datos-y-api.md §5).
 *
 * @param groupId       id del grupo o {@code null} en gastos personales.
 * @param payerId       id del pagador (en personales el servidor lo ignora y usa el usuario del token).
 * @param categoryId    id de la categoría (obligatorio).
 * @param concept       concepto del gasto (1–60 caracteres).
 * @param description   descripción opcional (máx. 300 caracteres).
 * @param amountCents   importe en céntimos (de 1 a 99.999.999, es decir, 0,01 € a 999.999,99 €).
 * @param date          fecha del gasto en formato {@code yyyy-MM-dd}, nunca futura.
 * @param paymentMethod método de pago.
 * @param receiptUrl    ruta relativa del ticket (p. ej. {@code images/9be2d0.jpg}) o {@code null}.
 * @param splitType     tipo de reparto ({@code null} en gastos personales).
 * @param splits        partes de los participantes ({@code null} en gastos personales).
 */
public record ExpenseRequest(
        @Schema(nullable = true) Long groupId,
        @Schema(nullable = true) Long payerId,
        @Schema(example = "2") @NotNull(message = "es obligatorio") Long categoryId,
        @Schema(example = "Cena") @NotBlank(message = "es obligatorio") @Size(max = 60, message = "máximo 60 caracteres") String concept,
        @Schema(nullable = true, example = "Cena con amigos") @Size(max = 300, message = "máximo 300 caracteres") String description,
        @Schema(example = "1250") @NotNull(message = "es obligatorio") @Min(value = 1, message = "debe ser mayor que 0") @Max(value = 99_999_999, message = "supera el máximo permitido (999.999,99 €)") Long amountCents,
        @Schema(example = "2026-12-15") @NotNull(message = "es obligatoria") @PastOrPresent(message = "no puede ser una fecha futura") LocalDate date,
        @Schema(example = "CARD") @NotNull(message = "es obligatorio") PaymentMethod paymentMethod,
        @Schema(nullable = true, example = "images/9be2d0.jpg") @Size(max = 300, message = "máximo 300 caracteres") String receiptUrl,
        @Schema(nullable = true) SplitType splitType,
        @Schema(nullable = true) List<@Valid ExpenseSplitDto> splits) {

}
