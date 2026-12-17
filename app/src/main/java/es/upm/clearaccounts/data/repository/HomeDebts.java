package es.upm.clearaccounts.data.repository;

import java.util.List;

/**
 * Lo que muestra Inicio sobre las deudas (F26), ya calculado con los datos de SQLite:
 * con quién tengo cuentas pendientes (persona y grupo) y mis últimos pagos.
 */
public final class HomeDebts {

    private final List<PersonBalance> people;
    private final List<SettlementRow> latestPayments;

    public HomeDebts(List<PersonBalance> people, List<SettlementRow> latestPayments) {
        this.people = people;
        this.latestPayments = latestPayments;
    }

    /**
     * Personas con un saldo entre dos distinto de 0, con el nombre de su grupo, de mayor a
     * menor importe absoluto (positivo: me debe; negativo: le debo).
     */
    public List<PersonBalance> getPeople() {
        return people;
    }

    /** Mis pagos más recientes (pago o cobro yo) de todos mis grupos, con el nombre del grupo. */
    public List<SettlementRow> getLatestPayments() {
        return latestPayments;
    }
}
