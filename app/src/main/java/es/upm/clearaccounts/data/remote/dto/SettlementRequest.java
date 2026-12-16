package es.upm.clearaccounts.data.remote.dto;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Cuerpo de POST /api/groups/{id}/settlements para registrar una liquidación.
 */
public final class SettlementRequest {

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

    public SettlementRequest(long fromUserId, long toUserId, long amountCents,
            String date, @Nullable String note) {
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
        this.amountCents = amountCents;
        this.date = date;
        this.note = note;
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

    public String getDate() {
        return date;
    }

    @Nullable
    public String getNote() {
        return note;
    }
}
