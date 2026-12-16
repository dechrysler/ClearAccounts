package es.upm.clearaccounts.domain;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Convierte y muestra importes sin utilizar números decimales aproximados.
 * Los importes de la aplicación se representan en céntimos mediante long.
 */
public final class Money {

    private static final BigDecimal MIN_EXPENSE =
            new BigDecimal("0.01");

    private static final BigDecimal MAX_EXPENSE =
            new BigDecimal("999999.99");

    /** Evita crear objetos de una clase que solo contiene utilidades. */
    private Money() {
    }

    /**
     * Valida un importe de gasto y lo convierte a céntimos.
     * Acepta coma o punto decimal, sin separadores de miles.
     *
     * @param text importe escrito por el usuario
     * @return importe exacto en céntimos
     * @throws IllegalArgumentException si el formato o el importe no son válidos
     */
    public static long parseExpenseAmount(String text) {
        if (text == null) {
            throw new IllegalArgumentException("El importe no puede ser nulo.");
        }

        String normalized = text.trim().replace(',', '.');

        // Admitimos números enteros o con uno o dos decimales.
        if (!normalized.matches("[0-9]+(?:\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Formato de importe incorrecto.");
        }

        // Construir desde texto conserva exactamente el valor decimal.
        BigDecimal amount = new BigDecimal(normalized);

        if (amount.compareTo(MIN_EXPENSE) < 0
                || amount.compareTo(MAX_EXPENSE) > 0) {
            throw new IllegalArgumentException("Importe fuera del rango permitido.");
        }

        // Desplazamos dos posiciones: 12,50 euros se convierten en 1250 céntimos.
        return amount.movePointRight(2).longValueExact();
    }

    /**
     * Muestra un importe en euros con formato español.
     * Admite valores negativos para poder mostrar también saldos.
     *
     * @param cents importe en céntimos
     * @return texto con separadores españoles y símbolo del euro
     */
    public static String format(long cents) {
        NumberFormat formatter = NumberFormat.getCurrencyInstance(
                Locale.forLanguageTag("es-ES"));

        return formatter.format(BigDecimal.valueOf(cents, 2));
    }
}