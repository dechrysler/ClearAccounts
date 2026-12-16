package es.upm.clearaccounts.backend.expense;

/**
 * Tipo de reparto de un gasto compartido (docs/modelo-datos-y-api.md §1).
 * En los gastos personales este campo es {@code null}.
 */
public enum SplitType {
    EQUAL,
    EXACT,
    PERCENT
}
