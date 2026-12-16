package es.upm.clearaccounts.data.repository;

import java.util.List;

/** Resumen de un mes para la pantalla de Inicio (F16). */
public final class MonthSummary {

    /** Lo gastado en una categoría (una porción del gráfico). */
    public static final class Slice {
        private final String name;
        private final String colorHex;
        private final long amountCents;

        public Slice(String name, String colorHex, long amountCents) {
            this.name = name;
            this.colorHex = colorHex;
            this.amountCents = amountCents;
        }

        public String getName() {
            return name;
        }

        public String getColorHex() {
            return colorHex;
        }

        public long getAmountCents() {
            return amountCents;
        }
    }

    private final long totalCents;
    private final List<Slice> slices;
    private final List<ExpenseRow> latest;
    private final long owedToMeCents;
    private final long iOweCents;

    public MonthSummary(long totalCents, List<Slice> slices, List<ExpenseRow> latest,
            long owedToMeCents, long iOweCents) {
        this.totalCents = totalCents;
        this.slices = slices;
        this.latest = latest;
        this.owedToMeCents = owedToMeCents;
        this.iOweCents = iOweCents;
    }

    /** Mi gasto del mes: personales + mi parte de los compartidos (especificación 6.4). */
    public long getTotalCents() {
        return totalCents;
    }

    /** Gasto por categoría, de mayor a menor. */
    public List<Slice> getSlices() {
        return slices;
    }

    /** Últimos movimientos del mes (máximo 5). */
    public List<ExpenseRow> getLatest() {
        return latest;
    }

    /** Lo que me deben en todos mis grupos. */
    public long getOwedToMeCents() {
        return owedToMeCents;
    }

    /** Lo que debo en todos mis grupos. */
    public long getIOweCents() {
        return iOweCents;
    }
}
