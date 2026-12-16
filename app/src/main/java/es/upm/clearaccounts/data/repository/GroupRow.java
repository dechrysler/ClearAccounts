package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

/** Una fila de la lista de grupos, ya preparada para pintar. */
public final class GroupRow {

    private final long groupId;
    private final String name;
    @Nullable
    private final String imageUrl;
    private final int memberCount;
    /** Mi saldo en el grupo: positivo = me deben; negativo = debo. */
    private final long myBalanceCents;

    public GroupRow(long groupId, String name, @Nullable String imageUrl, int memberCount,
            long myBalanceCents) {
        this.groupId = groupId;
        this.name = name;
        this.imageUrl = imageUrl;
        this.memberCount = memberCount;
        this.myBalanceCents = myBalanceCents;
    }

    public long getGroupId() {
        return groupId;
    }

    public String getName() {
        return name;
    }

    @Nullable
    public String getImageUrl() {
        return imageUrl;
    }

    public int getMemberCount() {
        return memberCount;
    }

    public long getMyBalanceCents() {
        return myBalanceCents;
    }
}
