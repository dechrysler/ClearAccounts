package es.upm.clearaccounts.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Reparto de un gasto compartido entre sus participantes (especificación 6.3).
 *
 * Todo en céntimos (long) para que el reparto cuadre siempre al céntimo. Es Java puro (sin
 * Android), así que se prueba con JUnit. La app calcula las partes y el servidor solo
 * comprueba que suman el total.
 *
 * Los participantes se tratan ordenados por id de usuario ascendente, para que el reparto de
 * los céntimos sobrantes sea siempre el mismo en todos los móviles.
 */
public final class SplitCalculator {

    private SplitCalculator() {
    }

    /**
     * Partes iguales: cada uno paga total / n; los céntimos que sobran (total % n) se dan, de
     * uno en uno, a los primeros participantes.
     * Ejemplo: 100,00 € entre 3 → 33,34 · 33,33 · 33,33.
     *
     * @param userIds participantes (se ordenan por id)
     * @return partes en el mismo orden que los ids ordenados
     */
    public static List<Share> equal(long totalCents, List<Long> userIds) {
        List<Long> ids = sorted(userIds);
        int n = ids.size();
        List<Share> shares = new ArrayList<>();
        if (n == 0) {
            return shares;
        }
        long base = totalCents / n;
        long remainder = totalCents % n;
        for (int i = 0; i < n; i++) {
            shares.add(new Share(ids.get(i), base + (i < remainder ? 1 : 0), null));
        }
        return shares;
    }

    /**
     * Porcentajes (en puntos básicos, 100 % = 10000). Cada parte es
     * floor(total × bp / 10000); los céntimos que faltan se dan a quien tenga el mayor resto
     * decimal (si empatan, al id menor).
     * Ejemplo: 10,00 € con 33,33 % · 33,33 % · 33,34 % → 3,33 · 3,33 · 3,34.
     *
     * @param percents porcentaje de cada participante, en el mismo orden que userIds
     * @throws IllegalArgumentException si los porcentajes no suman exactamente 100 %
     */
    public static List<Share> percent(long totalCents, List<Long> userIds, List<Integer> percents) {
        if (userIds.size() != percents.size()) {
            throw new IllegalArgumentException("Cada participante necesita un porcentaje");
        }
        long sum = 0;
        for (int bp : percents) {
            sum += bp;
        }
        if (sum != 10000) {
            throw new IllegalArgumentException("Los porcentajes deben sumar 100 %");
        }

        // Pares (id, porcentaje) ordenados por id.
        List<long[]> pairs = new ArrayList<>();
        for (int i = 0; i < userIds.size(); i++) {
            pairs.add(new long[]{userIds.get(i), percents.get(i)});
        }
        pairs.sort((a, b) -> Long.compare(a[0], b[0]));

        long[] amounts = new long[pairs.size()];
        long[] remainders = new long[pairs.size()];
        long assigned = 0;
        for (int i = 0; i < pairs.size(); i++) {
            long product = totalCents * pairs.get(i)[1];
            amounts[i] = product / 10000;          // parte entera (floor, todo es positivo)
            remainders[i] = product % 10000;        // «decimales» que se han perdido
            assigned += amounts[i];
        }

        // Repartimos los céntimos que faltan por orden de mayor resto (empate: id menor).
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < pairs.size(); i++) {
            order.add(i);
        }
        order.sort((a, b) -> remainders[a] != remainders[b]
                ? Long.compare(remainders[b], remainders[a])
                : Long.compare(pairs.get(a)[0], pairs.get(b)[0]));
        long missing = totalCents - assigned;
        for (int k = 0; k < missing; k++) {
            amounts[order.get(k)]++;
        }

        List<Share> shares = new ArrayList<>();
        for (int i = 0; i < pairs.size(); i++) {
            shares.add(new Share(pairs.get(i)[0], amounts[i], (int) pairs.get(i)[1]));
        }
        return shares;
    }

    /**
     * Importes exactos: se usan tal cual, pero tienen que sumar exactamente el total.
     *
     * @return la diferencia total − suma: 0 si cuadra, positiva si faltan céntimos por
     *         asignar, negativa si sobran
     */
    public static long exactDifference(long totalCents, List<Long> amountsCents) {
        long sum = 0;
        for (long amount : amountsCents) {
            sum += amount;
        }
        return totalCents - sum;
    }

    private static List<Long> sorted(List<Long> ids) {
        List<Long> copy = new ArrayList<>(ids);
        Collections.sort(copy);
        return copy;
    }

    /** Parte de un participante. */
    public static final class Share {
        private final long userId;
        private final long amountCents;
        /** Solo en reparto por porcentajes; si no, null. */
        private final Integer percentBp;

        public Share(long userId, long amountCents, Integer percentBp) {
            this.userId = userId;
            this.amountCents = amountCents;
            this.percentBp = percentBp;
        }

        public long getUserId() {
            return userId;
        }

        public long getAmountCents() {
            return amountCents;
        }

        public Integer getPercentBp() {
            return percentBp;
        }
    }
}
