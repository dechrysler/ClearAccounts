package es.upm.clearaccounts.data.model;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Pago registrado entre dos miembros de un grupo para saldar deudas.
 * Estas liquidaciones ajustan los saldos del grupo pero no cuentan como gasto del mes.
 */
public final class Settlement {

    @SerializedName("id")
    private final long id;

    @SerializedName("groupId")
    private final long groupId;

    @SerializedName("fromUserId")
    private final long fromUserId;

    @SerializedName("toUserId")
    private final long toUserId;

    @SerializedName("amountCents")
    private final long amountCents;

    @SerializedName("date")
    private final String date;

    @SerializedName("note")
    @Nullable
    private final String note;

    @SerializedName("createdBy")
    private final long createdBy;

    @SerializedName("createdAt")
    private final long createdAt;

    @SerializedName("updatedAt")
    private final long updatedAt;

    @SerializedName("deleted")
    private final boolean deleted;

    /**
     * Crea una instancia de liquidación.
     *
     * @param id identificador de la liquidación en el servidor
     * @param groupId identificador del grupo al que pertenece
     * @param fromUserId id del usuario que paga
     * @param toUserId id del usuario que recibe el pago
     * @param amountCents importe liquidado en céntimos
     * @param date fecha de la liquidación en formato yyyy-MM-dd
     * @param note nota opcional o null
     * @param createdBy id del usuario que registró la liquidación
     * @param createdAt fecha de creación en milisegundos UTC
     * @param updatedAt última modificación en milisegundos UTC
     * @param deleted indica si la liquidación fue borrada lógicamente en el servidor
     */
    public Settlement(long id, long groupId, long fromUserId, long toUserId, long amountCents,
            String date, @Nullable String note, long createdBy, long createdAt, long updatedAt,
            boolean deleted) {
        this.id = id;
        this.groupId = groupId;
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
        this.amountCents = amountCents;
        this.date = date;
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deleted = deleted;
    }

    /** Devuelve el identificador de la liquidación. */
    public long getId() {
        return id;
    }

    /** Devuelve el identificador del grupo. */
    public long getGroupId() {
        return groupId;
    }

    /** Devuelve el id del usuario que realiza el pago. */
    public long getFromUserId() {
        return fromUserId;
    }

    /** Devuelve el id del usuario que recibe el pago. */
    public long getToUserId() {
        return toUserId;
    }

    /** Devuelve el importe liquidado en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** Devuelve la fecha de la liquidación en formato yyyy-MM-dd. */
    public String getDate() {
        return date;
    }

    /** Devuelve la nota opcional o null. */
    @Nullable
    public String getNote() {
        return note;
    }

    /** Devuelve el id del usuario que registró la liquidación. */
    public long getCreatedBy() {
        return createdBy;
    }

    /** Devuelve la fecha de creación en milisegundos UTC. */
    public long getCreatedAt() {
        return createdAt;
    }

    /** Devuelve la fecha de última modificación en milisegundos UTC. */
    public long getUpdatedAt() {
        return updatedAt;
    }

    /** Indica si la liquidación ha sido marcada como borrada en el servidor. */
    public boolean isDeleted() {
        return deleted;
    }
}
