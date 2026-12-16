package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

/**
 * Datos de UNA fila de la lista de gastos, ya preparados para pintar.
 *
 * El adaptador no debe consultar la base de datos (está en el hilo principal), así que el
 * repositorio junta aquí en segundo plano lo que hace falta de varias tablas: el gasto, el
 * nombre de su categoría, el del grupo y mi parte.
 */
public final class ExpenseRow {

    private final long expenseId;
    private final String concept;
    private final String date;
    private final String subtitle;
    private final long myAmountCents;
    private final long totalCents;
    private final boolean shared;
    @Nullable
    private final String imagePath;

    public ExpenseRow(long expenseId, String concept, String date, String subtitle,
            long myAmountCents, long totalCents, boolean shared, @Nullable String imagePath) {
        this.expenseId = expenseId;
        this.concept = concept;
        this.date = date;
        this.subtitle = subtitle;
        this.myAmountCents = myAmountCents;
        this.totalCents = totalCents;
        this.shared = shared;
        this.imagePath = imagePath;
    }

    public long getExpenseId() {
        return expenseId;
    }

    public String getConcept() {
        return concept;
    }

    /** Fecha del gasto en formato yyyy-MM-dd. */
    public String getDate() {
        return date;
    }

    /** «Restaurantes» o «Restaurantes · Viaje a Sevilla» si es de un grupo. */
    public String getSubtitle() {
        return subtitle;
    }

    /** Lo que me corresponde a mí: todo si es personal, mi parte si es compartido. */
    public long getMyAmountCents() {
        return myAmountCents;
    }

    public long getTotalCents() {
        return totalCents;
    }

    public boolean isShared() {
        return shared;
    }

    /**
     * Imagen de la fila (ruta relativa del servidor): la foto del ticket si la hay; si no,
     * el icono de la categoría. Así toda fila lleva una imagen descargada del servidor
     * (requisito mínimo «custom list view con información multimedia»).
     */
    @Nullable
    public String getImagePath() {
        return imagePath;
    }
}
