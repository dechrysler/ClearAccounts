package es.upm.clearaccounts.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Saldos de un grupo y deudas simplificadas (especificación 6.5).
 *
 * Se calcula en la app con los datos de SQLite, así funciona sin conexión. Java puro: se
 * prueba con JUnit.
 *
 * Saldo de un miembro = lo que ha pagado − la suma de sus partes
 *                       + liquidaciones que ha pagado − liquidaciones que ha recibido.
 * Positivo: le deben dinero. Negativo: debe dinero. La suma de todos los saldos es 0.
 */
public final class BalanceCalculator {

    private BalanceCalculator() {
    }

    /** Lo mínimo de un gasto que hace falta para los saldos. */
    public static final class ExpenseData {
        final long payerId;
        final long amountCents;
        final Map<Long, Long> sharesByUser;

        public ExpenseData(long payerId, long amountCents, Map<Long, Long> sharesByUser) {
            this.payerId = payerId;
            this.amountCents = amountCents;
            this.sharesByUser = sharesByUser;
        }
    }

    /** Lo mínimo de una liquidación: from le paga amount a to. */
    public static final class SettlementData {
        final long fromUserId;
        final long toUserId;
        final long amountCents;

        public SettlementData(long fromUserId, long toUserId, long amountCents) {
            this.fromUserId = fromUserId;
            this.toUserId = toUserId;
            this.amountCents = amountCents;
        }
    }

    /** Un pago sugerido para saldar deudas: from paga amount a to. */
    public static final class Transfer {
        private final long fromUserId;
        private final long toUserId;
        private final long amountCents;

        public Transfer(long fromUserId, long toUserId, long amountCents) {
            this.fromUserId = fromUserId;
            this.toUserId = toUserId;
            this.amountCents = amountCents;
        }

        public long getFromUserId() {
            return fromUserId;
        }

        public long getToUserId() {
            return toUserId;
        }

        public long getAmountCents() {
            return amountCents;
        }
    }

    /**
     * Calcula el saldo de cada miembro.
     *
     * @param memberIds miembros del grupo (aparecen aunque su saldo sea 0)
     * @return saldo en céntimos por id de usuario, ordenado por id
     */
    public static Map<Long, Long> balances(Collection<Long> memberIds,
            List<ExpenseData> expenses, List<SettlementData> settlements) {
        Map<Long, Long> balances = new TreeMap<>();
        for (long id : memberIds) {
            balances.put(id, 0L);
        }
        for (ExpenseData expense : expenses) {
            add(balances, expense.payerId, expense.amountCents);           // ha pagado
            for (Map.Entry<Long, Long> share : expense.sharesByUser.entrySet()) {
                add(balances, share.getKey(), -share.getValue());         // le corresponde
            }
        }
        for (SettlementData settlement : settlements) {
            add(balances, settlement.fromUserId, settlement.amountCents);  // ha pagado su deuda
            add(balances, settlement.toUserId, -settlement.amountCents);   // ya ha cobrado
        }
        return balances;
    }

    /**
     * Saldo directo entre {@code me} y cada otro miembro (especificación 6.5, «Saldo entre dos
     * personas»): partes del otro en gastos que pagué yo, menos mi parte en gastos que pagó
     * él, más los pagos míos a él y menos los pagos suyos a mí. Los gastos pagados por un
     * tercero no cuentan.
     *
     * Positivo: el otro me debe; negativo: le debo. La suma de todos los valores coincide con
     * mi saldo en {@link #balances(Collection, List, List)}.
     *
     * @param me id del usuario desde el que se calcula
     * @param memberIds todos los miembros del grupo (uno de ellos es me)
     * @param expenses gastos del grupo
     * @param settlements liquidaciones del grupo
     * @return saldo en céntimos por cada miembro distinto de me, ordenado por id
     */
    public static Map<Long, Long> pairwise(long me, Collection<Long> memberIds,
            List<ExpenseData> expenses, List<SettlementData> settlements) {
        Map<Long, Long> pairwise = new TreeMap<>();
        // Una entrada por cada otro miembro, aunque no tenga movimientos conmigo.
        for (long id : memberIds) {
            if (id != me) {
                pairwise.put(id, 0L);
            }
        }
        for (ExpenseData expense : expenses) {
            if (expense.payerId == me) {
                // He pagado yo: cada otro participante me debe su parte.
                for (Map.Entry<Long, Long> share : expense.sharesByUser.entrySet()) {
                    addIfMember(pairwise, share.getKey(), share.getValue());
                }
            } else {
                // Ha pagado otro miembro: yo le debo mi parte (solo con ese pagador).
                Long myShare = expense.sharesByUser.get(me);
                if (myShare != null) {
                    addIfMember(pairwise, expense.payerId, -myShare);
                }
            }
        }
        for (SettlementData settlement : settlements) {
            if (settlement.fromUserId == me) {
                // Un pago mío a él reduce lo que le debo: cuenta como positivo.
                addIfMember(pairwise, settlement.toUserId, settlement.amountCents);
            } else if (settlement.toUserId == me) {
                // Un pago suyo a mí reduce lo que me debe: cuenta como negativo.
                addIfMember(pairwise, settlement.fromUserId, -settlement.amountCents);
            }
        }
        return pairwise;
    }

    /** Suma un importe al miembro indicado solo si es otro miembro del grupo. */
    private static void addIfMember(Map<Long, Long> pairwise, long userId, long delta) {
        Long current = pairwise.get(userId);
        if (current != null) {
            pairwise.put(userId, current + delta);
        }
    }

    /**
     * Deudas simplificadas: mientras queden saldos distintos de 0, quien más debe le paga
     * min(deuda, crédito) a quien más le deben (si empatan, id menor primero). Salen como
     * mucho n − 1 pagos.
     */
    public static List<Transfer> simplify(Map<Long, Long> balances) {
        Map<Long, Long> remaining = new TreeMap<>(balances);
        List<Transfer> transfers = new ArrayList<>();
        while (true) {
            Long debtor = null;
            Long creditor = null;
            for (Map.Entry<Long, Long> entry : remaining.entrySet()) {
                long value = entry.getValue();
                // TreeMap recorre por id ascendente: con «<» / «>» estrictos gana el id menor.
                if (value < 0 && (debtor == null || value < remaining.get(debtor))) {
                    debtor = entry.getKey();
                }
                if (value > 0 && (creditor == null || value > remaining.get(creditor))) {
                    creditor = entry.getKey();
                }
            }
            if (debtor == null || creditor == null) {
                return transfers;
            }
            long amount = Math.min(-remaining.get(debtor), remaining.get(creditor));
            transfers.add(new Transfer(debtor, creditor, amount));
            remaining.put(debtor, remaining.get(debtor) + amount);
            remaining.put(creditor, remaining.get(creditor) - amount);
        }
    }

    private static void add(Map<Long, Long> balances, long userId, long delta) {
        Long current = balances.get(userId);
        balances.put(userId, (current == null ? 0L : current) + delta);
    }
}
