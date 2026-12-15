package es.upm.clearaccounts.backend.expense;

/**
 * Método de pago de un gasto (docs/modelo-datos-y-api.md §1).
 */
public enum PaymentMethod {
    CASH,
    CARD,
    BIZUM,
    TRANSFER,
    OTHER
}
