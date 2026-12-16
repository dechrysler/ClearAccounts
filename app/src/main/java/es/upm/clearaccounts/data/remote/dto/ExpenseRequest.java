package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import java.util.List;

import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;

/**
 * Cuerpo de POST /api/expenses y PUT /api/expenses/{id}.
 * Cuando es un gasto personal, groupId, splitType y splits van a null.
 */
public final class ExpenseRequest {

    @SerializedName("groupId")
    @Nullable
    private final Long groupId;

    @SerializedName("payerId")
    @Nullable
    private final Long payerId;

    @SerializedName("categoryId")
    private final long categoryId;

    @SerializedName("concept")
    private final String concept;

    @SerializedName("description")
    @Nullable
    private final String description;

    @SerializedName("amountCents")
    private final long amountCents;

    @SerializedName("date")
    private final String date;

    @SerializedName("paymentMethod")
    private final PaymentMethod paymentMethod;

    @SerializedName("receiptUrl")
    @Nullable
    private final String receiptUrl;

    @SerializedName("splitType")
    @Nullable
    private final SplitType splitType;

    @SerializedName("splits")
    @Nullable
    private final List<ExpenseSplit> splits;

    public ExpenseRequest(@Nullable Long groupId, @Nullable Long payerId, long categoryId,
            String concept, @Nullable String description, long amountCents, String date,
            PaymentMethod paymentMethod, @Nullable String receiptUrl,
            @Nullable SplitType splitType, @Nullable List<ExpenseSplit> splits) {
        this.groupId = groupId;
        this.payerId = payerId;
        this.categoryId = categoryId;
        this.concept = concept;
        this.description = description;
        this.amountCents = amountCents;
        this.date = date;
        this.paymentMethod = paymentMethod;
        this.receiptUrl = receiptUrl;
        this.splitType = splitType;
        this.splits = splits;
    }

    @Nullable
    public Long getGroupId() {
        return groupId;
    }

    @Nullable
    public Long getPayerId() {
        return payerId;
    }

    public long getCategoryId() {
        return categoryId;
    }

    public String getConcept() {
        return concept;
    }

    @Nullable
    public String getDescription() {
        return description;
    }

    public long getAmountCents() {
        return amountCents;
    }

    public String getDate() {
        return date;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    @Nullable
    public String getReceiptUrl() {
        return receiptUrl;
    }

    @Nullable
    public SplitType getSplitType() {
        return splitType;
    }

    @Nullable
    public List<ExpenseSplit> getSplits() {
        return splits;
    }
}
