package es.upm.clearaccounts.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Comprueba las conversiones, los límites y el formato de los importes.
 */
public class MoneyTest {

    /** Comprueba importes válidos, ambos separadores y los límites incluidos. */
    @Test
    public void parsesValidExpenseAmounts() {
        assertEquals(1L, Money.parseExpenseAmount("0,01"));
        assertEquals(100L, Money.parseExpenseAmount("1"));
        assertEquals(1250L, Money.parseExpenseAmount("12,50"));
        assertEquals(1250L, Money.parseExpenseAmount("12.50"));
        assertEquals(1250L, Money.parseExpenseAmount(" 12,5 "));
        assertEquals(99_999_999L, Money.parseExpenseAmount("999999,99"));
    }

    /** Comprueba que se rechazan textos vacíos, ambiguos o mal formados. */
    @Test
    public void rejectsInvalidFormats() {
        String[] invalidAmounts = {
                null, "", " ",
                "abc", "12,345", "12.",
                "1.234,56", "1,234.56",
                "12€", "1e2", "12 50"
        };

        for (String amount : invalidAmounts) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Money.parseExpenseAmount(amount));
        }
    }

    /** Comprueba que un gasto debe ser positivo y no superar el máximo. */
    @Test
    public void rejectsAmountsOutsideExpenseRange() {
        String[] invalidAmounts = {
                "0", "0,00", "-1", "1000000"
        };

        for (String amount : invalidAmounts) {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> Money.parseExpenseAmount(amount));
        }
    }

    /** Comprueba el formato español para importes positivos, negativos y cero. */
    @Test
    public void formatsAmountsInSpanish() {
        assertEquals("12,50 €", normalizeSpaces(Money.format(1250L)));
        assertEquals("-12,50 €", normalizeSpaces(Money.format(-1250L)));
        assertEquals("0,00 €", normalizeSpaces(Money.format(0L)));
    }

    /** Normaliza los espacios monetarios especiales que puede utilizar Java. */
    private String normalizeSpaces(String text) {
        return text.replace('\u00A0', ' ').replace('\u202F', ' ');
    }
}