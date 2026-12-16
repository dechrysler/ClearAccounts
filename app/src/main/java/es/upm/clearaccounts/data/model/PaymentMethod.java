package es.upm.clearaccounts.data.model;

/**
 * Métodos de pago disponibles al momento de registrar un gasto.
 * Coinciden con los valores en mayúsculas devueltos por la API.
 */
public enum PaymentMethod {
    CASH,
    CARD,
    BIZUM,
    TRANSFER,
    OTHER
}
