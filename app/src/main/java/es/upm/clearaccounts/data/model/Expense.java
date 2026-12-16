package es.upm.clearaccounts.data.model;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Gasto registrado en ClearAccounts, puede ser personal o compartido dentro de un grupo.
 * Cuando es personal: groupId, splitType y splits son nulos en el JSON.
 */
public final class Expense {

    @SerializedName("id")
    private final long id;

    @SerializedName("groupId")
    @Nullable
    private final Long groupId;

    @SerializedName("createdBy")
    private final long createdBy;

    @SerializedName("payerId")
    private final long payerId;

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

    @SerializedName("createdAt")
    private final long createdAt;

    @SerializedName("updatedAt")
    private final long updatedAt;

    @SerializedName("deleted")
    private final boolean deleted;

    /**
     * Crea una instancia de gasto.
     *
     * @param id identificador del gasto en el servidor
     * @param groupId identificador del grupo o null si es un gasto personal
     * @param createdBy id del usuario que creó el gasto
     * @param payerId id del usuario que pagó el gasto
     * @param categoryId id de la categoría del gasto
     * @param concept título breve del gasto
     * @param description descripción opcional o null
     * @param amountCents importe total del gasto en céntimos
     * @param date fecha del gasto en formato yyyy-MM-dd
     * @param paymentMethod método de pago utilizado
     * @param receiptUrl ruta relativa de la foto del ticket o null
     * @param splitType tipo de reparto si es compartido o null si es personal
     * @param splits partes del reparto si es compartido o null si es personal
     * @param createdAt fecha de creación en milisegundos UTC
     * @param updatedAt última modificación en milisegundos UTC
     * @param deleted indica si el gasto fue borrado lógicamente en el servidor
     */
    public Expense(long id, @Nullable Long groupId, long createdBy, long payerId,
            long categoryId, String concept, @Nullable String description, long amountCents,
            String date, PaymentMethod paymentMethod, @Nullable String receiptUrl,
            @Nullable SplitType splitType, @Nullable List<ExpenseSplit> splits,
            long createdAt, long updatedAt, boolean deleted) {
        this.id = id;
        this.groupId = groupId;
        this.createdBy = createdBy;
        this.payerId = payerId;
        this.categoryId = categoryId;
        this.concept = concept;
        this.description = description;
        this.amountCents = amountCents;
        this.date = date;
        this.paymentMethod = paymentMethod;
        this.receiptUrl = receiptUrl;
        this.splitType = splitType;

        // La lista se copia y se hace inmutable
        this.splits = splits == null ? null : Collections.unmodifiableList(new ArrayList<>(splits));
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deleted = deleted;
    }

    /** Devuelve el identificador del gasto. */
    public long getId() {
        return id;
    }

    /** Devuelve el identificador del grupo o null si es un gasto personal. */
    @Nullable
    public Long getGroupId() {
        return groupId;
    }

    /** Indica si el gasto pertenece a un grupo compartido. */
    public boolean isShared() {
        return groupId != null;
    }

    /** Devuelve el id del usuario que registró el gasto. */
    public long getCreatedBy() {
        return createdBy;
    }

    /** Devuelve el id del usuario que realizó el pago. */
    public long getPayerId() {
        return payerId;
    }

    /** Devuelve el id de la categoría asignada al gasto. */
    public long getCategoryId() {
        return categoryId;
    }

    /** Devuelve el concepto del gasto. */
    public String getConcept() {
        return concept;
    }

    /** Devuelve la descripción opcional del gasto o null. */
    @Nullable
    public String getDescription() {
        return description;
    }

    /** Devuelve el importe total del gasto en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** Devuelve la fecha del gasto en formato yyyy-MM-dd. */
    public String getDate() {
        return date;
    }

    /** Devuelve el método de pago del gasto. */
    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    /** Devuelve la ruta relativa de la foto del ticket o null. */
    @Nullable
    public String getReceiptUrl() {
        return receiptUrl;
    }

    /** Devuelve el tipo de reparto o null si es un gasto personal. */
    @Nullable
    public SplitType getSplitType() {
        return splitType;
    }

    /**
     * Devuelve las partes del reparto como lista inmutable.
     * Si el gasto es personal o el JSON trajo null, devuelve una lista vacía para evitar nulos.
     */
    public List<ExpenseSplit> getSplits() {
        // Caso especial: si es gasto personal, devolvemos lista vacía para evitar nulls.
        if (splits == null || splits.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(splits);
    }

    /** Devuelve la fecha de creación en milisegundos UTC. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** Devuelve la fecha de última modificación en milisegundos UTC. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** Indica si el gasto ha sido marcado como borrado en el servidor. */
    public boolean isDeleted() {
        return deleted;
    }
}
