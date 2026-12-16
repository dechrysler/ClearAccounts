package es.upm.clearaccounts.data.model;

/**
 * Métodos de pago admitidos al registrar un gasto.
 * Coinciden con los valores en mayúsculas que devuelve la API.
 */
public enum PaymentMethod {
    CASH,
    CARD,
    BIZUM,
    TRANSFER,
    OTHER
}
