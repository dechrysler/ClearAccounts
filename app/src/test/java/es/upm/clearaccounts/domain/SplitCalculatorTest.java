package es.upm.clearaccounts.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Tests del reparto de gastos con los ejemplos de la especificación 6.3. */
public class SplitCalculatorTest {

    @Test
    public void equal_100EurosEntre3_elCentimoSobranteVaAlPrimero() {
        List<SplitCalculator.Share> shares =
                SplitCalculator.equal(10000, Arrays.asList(3L, 1L, 2L));

        // Ordenados por id: 1, 2, 3.
        assertEquals(1L, shares.get(0).getUserId());
        assertEquals(3334, shares.get(0).getAmountCents());
        assertEquals(3333, shares.get(1).getAmountCents());
        assertEquals(3333, shares.get(2).getAmountCents());
        assertNull(shares.get(0).getPercentBp());
    }

    @Test
    public void equal_divisionExacta() {
        List<SplitCalculator.Share> shares =
                SplitCalculator.equal(12000, Arrays.asList(1L, 2L, 3L, 4L));
        for (SplitCalculator.Share share : shares) {
            assertEquals(3000, share.getAmountCents());
        }
    }

    @Test
    public void equal_sumaSiempreElTotal() {
        List<SplitCalculator.Share> shares =
                SplitCalculator.equal(1001, Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 7L));
        long sum = 0;
        for (SplitCalculator.Share share : shares) {
            sum += share.getAmountCents();
        }
        assertEquals(1001, sum);
    }

    @Test
    public void percent_ejemploDeLaEspecificacion() {
        List<SplitCalculator.Share> shares = SplitCalculator.percent(1000,
                Arrays.asList(1L, 2L, 3L), Arrays.asList(3333, 3333, 3334));

        assertEquals(333, shares.get(0).getAmountCents());
        assertEquals(333, shares.get(1).getAmountCents());
        assertEquals(334, shares.get(2).getAmountCents());
        assertEquals(Integer.valueOf(3334), shares.get(2).getPercentBp());
    }

    @Test
    public void percent_elCentimoVaAlMayorResto() {
        // 10,01 € al 50/50 → 500,5 cada uno: el céntimo va al id menor (empate de restos).
        List<SplitCalculator.Share> shares = SplitCalculator.percent(1001,
                Arrays.asList(2L, 1L), Arrays.asList(5000, 5000));

        assertEquals(1L, shares.get(0).getUserId());
        assertEquals(501, shares.get(0).getAmountCents());
        assertEquals(500, shares.get(1).getAmountCents());
    }

    @Test(expected = IllegalArgumentException.class)
    public void percent_queNoSuma100_esError() {
        SplitCalculator.percent(1000, Arrays.asList(1L, 2L), Arrays.asList(5000, 4000));
    }

    @Test
    public void exactDifference_indicaCuantoFaltaOSobra() {
        assertEquals(0, SplitCalculator.exactDifference(5000, Arrays.asList(2000L, 3000L)));
        assertEquals(1000, SplitCalculator.exactDifference(5000, Arrays.asList(2000L, 2000L)));
        assertEquals(-500, SplitCalculator.exactDifference(5000, Arrays.asList(3000L, 2500L)));
    }
}
