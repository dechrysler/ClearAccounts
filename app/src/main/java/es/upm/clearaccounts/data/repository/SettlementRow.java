package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

/**
 * Fila del historial de pagos de un grupo (F25) ya preparada para pintar: quién paga, quién
 * recibe, cuánto, cuándo, la nota y si el pago lo registré yo (solo entonces se puede borrar,
 * especificación 6.6).
 *
 * Los nombres ya vienen resueltos («Tú» para mí) y el importe en céntimos, como en el resto de
 * la app. También la usará Inicio (F26) para los últimos pagos, donde además se rellena el
 * nombre del grupo.
 */
public final class SettlementRow {

    private final long id;
    private final long groupId;
    @Nullable
    private final String groupName;
    private final long fromUserId;
    private final String fromName;
    private final long toUserId;
    private final String toName;
    private final long amountCents;
    private final String date;
    @Nullable
    private final String note;
    private final boolean createdByMe;

    /**
     * Crea la fila de un pago.
     *
     * @param id id del pago en el servidor (se usa para borrarlo)
     * @param groupId grupo al que pertenece el pago
     * @param groupName nombre del grupo o null cuando la lista ya está dentro del grupo
     * @param fromUserId id de quien paga
     * @param fromName nombre de quien paga para mostrar («Tú» para mí)
     * @param toUserId id de quien recibe
     * @param toName nombre de quien recibe para mostrar («Tú» para mí)
     * @param amountCents importe del pago en céntimos (siempre positivo)
     * @param date fecha del pago en formato yyyy-MM-dd
     * @param note nota opcional del pago o null
     * @param createdByMe true si el pago lo registré yo (solo entonces se puede borrar)
     */
    public SettlementRow(long id, long groupId, @Nullable String groupName, long fromUserId,
            String fromName, long toUserId, String toName, long amountCents, String date,
            @Nullable String note, boolean createdByMe) {
        this.id = id;
        this.groupId = groupId;
        this.groupName = groupName;
        this.fromUserId = fromUserId;
        this.fromName = fromName;
        this.toUserId = toUserId;
        this.toName = toName;
        this.amountCents = amountCents;
        this.date = date;
        this.note = note;
        this.createdByMe = createdByMe;
    }

    /** Id del pago en el servidor. */
    public long getId() {
        return id;
    }

    /** Grupo al que pertenece el pago. */
    public long getGroupId() {
        return groupId;
    }

    /** Nombre del grupo o null si la fila se muestra dentro del propio grupo. */
    @Nullable
    public String getGroupName() {
        return groupName;
    }

    /** Id de quien paga. */
    public long getFromUserId() {
        return fromUserId;
    }

    /** Nombre de quien paga para mostrar. */
    public String getFromName() {
        return fromName;
    }

    /** Id de quien recibe. */
    public long getToUserId() {
        return toUserId;
    }

    /** Nombre de quien recibe para mostrar. */
    public String getToName() {
        return toName;
    }

    /** Importe del pago en céntimos. */
    public long getAmountCents() {
        return amountCents;
    }

    /** Fecha del pago en formato yyyy-MM-dd. */
    public String getDate() {
        return date;
    }

    /** Nota del pago o null si no tiene. */
    @Nullable
    public String getNote() {
        return note;
    }

    /** Indica si el pago lo registré yo (solo quien lo registró puede borrarlo). */
    public boolean isCreatedByMe() {
        return createdByMe;
    }
}
