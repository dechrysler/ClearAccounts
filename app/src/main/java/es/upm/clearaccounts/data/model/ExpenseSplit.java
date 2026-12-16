package es.upm.clearaccounts.data.model;

import androidx.annotation.Nullable;

import com.google.gson.annotations.SerializedName;

/**
 * Parte que le corresponde pagar a un participante dentro de un gasto compartido.
 * Los importes se guardan en cts y el porcentaje en puntos básicos (100 % = 10000).
 */
public final class ExpenseSplit {

    @SerializedName("userId")
    private final long userId;

    @SerializedName("amountCents")
    private final long amountCents;

    @SerializedName("percentBp")
    @Nullable
    private final Integer percentBp;

    /**
     * Crea una instancia de parte de gasto.
     *
     * @param userId identificador del participante
     * @param amountCents importe asignado al participante en céntimos
     * @param percentBp porcentaje en puntos básicos (100 % = 10000 Bp) o null
     */
    public ExpenseSplit(long userId, long amountCents, @Nullable Integer percentBp) {
        this.userId = userId;
        this.amountCents = amountCents;
        this.percentBp = percentBp;
    }

    /** Devuelve el identificador del participante. */
    public long getUserId() {
        return userId;
    }

    /** Devuelve la parte asignada en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** Devuelve el porcentaje en puntos básicos (100 % = 10000 Bp) o null si no aplica. */
    @Nullable
    public Integer getPercentBp() {
        return percentBp;
    }
}
