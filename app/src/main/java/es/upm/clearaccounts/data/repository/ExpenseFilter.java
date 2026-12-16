package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

/** Filtros de la lista de gastos. Todos opcionales: null / 0 = «todos». */
public final class ExpenseFilter {

    /** Qué tipo de gastos mostrar. */
    public enum Type { ALL, PERSONAL, SHARED }

    @Nullable
    private final String text;
    /** Mes en formato yyyy-MM, o null para todos los meses. */
    @Nullable
    private final String yearMonth;
    /** Id de categoría, o 0 para todas. */
    private final long categoryId;
    private final Type type;

    public ExpenseFilter(@Nullable String text, @Nullable String yearMonth, long categoryId,
            Type type) {
        this.text = text;
        this.yearMonth = yearMonth;
        this.categoryId = categoryId;
        this.type = type;
    }

    /** Sin filtros. */
    public static ExpenseFilter none() {
        return new ExpenseFilter(null, null, 0, Type.ALL);
    }

    @Nullable
    public String getText() {
        return text;
    }

    @Nullable
    public String getYearMonth() {
        return yearMonth;
    }

    public long getCategoryId() {
        return categoryId;
    }

    public Type getType() {
        return type;
    }
}
