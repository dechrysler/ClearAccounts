package es.upm.clearaccounts.backend.expense;

import java.time.LocalDate;
import java.util.List;

/**
 * Gasto tal y como viaja en el JSON (objeto {@code Expense} de docs/modelo-datos-y-api.md §3).
 *
 * <p>En un gasto personal, {@code groupId}, {@code splitType} y {@code splits} son {@code null}.</p>
 */
public record ExpenseDto(
        Long id,
        Long groupId,
        Long createdBy,
        Long payerId,
        Long categoryId,
        String concept,
        String description,
        long amountCents,
        LocalDate date,
        PaymentMethod paymentMethod,
        String receiptUrl,
        SplitType splitType,
        List<ExpenseSplitDto> splits,
        long createdAt,
        long updatedAt,
        boolean deleted) {

    /**
     * Convierte una entidad {@link Expense} y sus partes (o {@code null} si es personal) al
     * DTO del contrato.
     *
     * @param expense entidad guardada en la base de datos.
     * @param splits  partes del reparto si es compartido, o {@code null} si es personal.
     * @return objeto JSON del contrato.
     */
    public static ExpenseDto from(Expense expense, List<ExpenseSplit> splits) {
        List<ExpenseSplitDto> splitDtos = (expense.getGroupId() == null || splits == null)
                ? null
                : splits.stream().map(ExpenseSplitDto::from).toList();
        return new ExpenseDto(
                expense.getId(),
                expense.getGroupId(),
                expense.getCreatedBy(),
                expense.getPayerId(),
                expense.getCategoryId(),
                expense.getConcept(),
                expense.getDescription(),
                expense.getAmountCents(),
                expense.getExpenseDate(),
                expense.getPaymentMethod(),
                expense.getReceiptUrl(),
                expense.getSplitType(),
                splitDtos,
                expense.getCreatedAt(),
                expense.getUpdatedAt(),
                expense.isDeleted());
    }

}
