package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Expense;

/**
 * Todo lo que muestra la pantalla de detalle de un gasto, ya resuelto (nombres de la
 * categoría, del grupo y de las personas) para no consultar SQLite desde la interfaz.
 */
public final class ExpenseDetail {

    /** Una línea del reparto: «Ana · 30,00 €». */
    public static final class SplitLine {
        private final long userId;
        private final String name;
        private final long amountCents;
        @Nullable
        private final Integer percentBp;

        public SplitLine(long userId, String name, long amountCents, @Nullable Integer percentBp) {
            this.userId = userId;
            this.name = name;
            this.amountCents = amountCents;
            this.percentBp = percentBp;
        }

        public long getUserId() {
            return userId;
        }

        public String getName() {
            return name;
        }

        public long getAmountCents() {
            return amountCents;
        }

        @Nullable
        public Integer getPercentBp() {
            return percentBp;
        }
    }

    private final Expense expense;
    private final String categoryName;
    @Nullable
    private final String categoryIconUrl;
    @Nullable
    private final String groupName;
    private final String payerName;
    private final String creatorName;
    private final List<SplitLine> splits;
    private final boolean createdByMe;

    public ExpenseDetail(Expense expense, String categoryName, @Nullable String categoryIconUrl,
            @Nullable String groupName, String payerName, String creatorName,
            List<SplitLine> splits, boolean createdByMe) {
        this.expense = expense;
        this.categoryName = categoryName;
        this.categoryIconUrl = categoryIconUrl;
        this.groupName = groupName;
        this.payerName = payerName;
        this.creatorName = creatorName;
        this.splits = splits;
        this.createdByMe = createdByMe;
    }

    public Expense getExpense() {
        return expense;
    }

    public String getCategoryName() {
        return categoryName;
    }

    @Nullable
    public String getCategoryIconUrl() {
        return categoryIconUrl;
    }

    @Nullable
    public String getGroupName() {
        return groupName;
    }

    public String getPayerName() {
        return payerName;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public List<SplitLine> getSplits() {
        return splits;
    }

    /** Solo quien creó el gasto puede editarlo o borrarlo (especificación 6.7). */
    public boolean isCreatedByMe() {
        return createdByMe;
    }
}
