package es.upm.clearaccounts.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tests de saldos y deudas simplificadas con los ejemplos de la especificación 6.5. */
public class BalanceCalculatorTest {

    private static Map<Long, Long> shares(long... idAndAmount) {
        Map<Long, Long> map = new HashMap<>();
        for (int i = 0; i < idAndAmount.length; i += 2) {
            map.put(idAndAmount[i], idAndAmount[i + 1]);
        }
        return map;
    }

    @Test
    public void ejemploDeLaEspecificacion() {
        // A (1) paga 90 € entre A, B y C; B (2) paga 30 € entre B y C (3).
        List<BalanceCalculator.ExpenseData> expenses = Arrays.asList(
                new BalanceCalculator.ExpenseData(1, 9000, shares(1, 3000, 2, 3000, 3, 3000)),
                new BalanceCalculator.ExpenseData(2, 3000, shares(2, 1500, 3, 1500)));

        Map<Long, Long> balances = BalanceCalculator.balances(Arrays.asList(1L, 2L, 3L),
                expenses, Collections.emptyList());

        assertEquals(Long.valueOf(6000), balances.get(1L));
        assertEquals(Long.valueOf(-1500), balances.get(2L));
        assertEquals(Long.valueOf(-4500), balances.get(3L));

        List<BalanceCalculator.Transfer> transfers = BalanceCalculator.simplify(balances);
        assertEquals(2, transfers.size());
        // Primero paga quien más debe: C paga 45 € a A; después B paga 15 € a A.
        assertEquals(3L, transfers.get(0).getFromUserId());
        assertEquals(1L, transfers.get(0).getToUserId());
        assertEquals(4500, transfers.get(0).getAmountCents());
        assertEquals(2L, transfers.get(1).getFromUserId());
        assertEquals(1500, transfers.get(1).getAmountCents());
    }

    @Test
    public void unaLiquidacionReduceLaDeuda() {
        List<BalanceCalculator.ExpenseData> expenses = Collections.singletonList(
                new BalanceCalculator.ExpenseData(1, 12000,
                        shares(1, 3000, 2, 3000, 3, 3000, 4, 3000)));
        // B (2) le paga a A (1) sus 30 €.
        List<BalanceCalculator.SettlementData> settlements = Collections.singletonList(
                new BalanceCalculator.SettlementData(2, 1, 3000));

        Map<Long, Long> balances = BalanceCalculator.balances(Arrays.asList(1L, 2L, 3L, 4L),
                expenses, settlements);

        assertEquals(Long.valueOf(6000), balances.get(1L));
        assertEquals(Long.valueOf(0), balances.get(2L));
        assertEquals(2, BalanceCalculator.simplify(balances).size());
    }

    @Test
    public void losSaldosSumanCero() {
        List<BalanceCalculator.ExpenseData> expenses = Arrays.asList(
                new BalanceCalculator.ExpenseData(1, 1001, shares(1, 334, 2, 334, 3, 333)),
                new BalanceCalculator.ExpenseData(3, 5000, shares(2, 5000)));
        Map<Long, Long> balances = BalanceCalculator.balances(Arrays.asList(1L, 2L, 3L),
                expenses, Collections.emptyList());
        long sum = 0;
        for (long value : balances.values()) {
            sum += value;
        }
        assertEquals(0, sum);
        assertTrue(BalanceCalculator.simplify(balances).size() <= 2);
    }

    @Test
    public void sinDeudasNoHayPagos() {
        Map<Long, Long> balances = BalanceCalculator.balances(Arrays.asList(1L, 2L),
                Collections.emptyList(), Collections.emptyList());
        assertTrue(BalanceCalculator.simplify(balances).isEmpty());
    }
}
