package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

/**
 * Saldo directo con una persona (F24, F26): la deuda entre ella y yo sin simplificar
 * (especificación 6.5, «Saldo entre dos personas»).
 *
 * Se usa tanto en la pestaña Saldos de un grupo (groupName = null) como en Inicio, donde
 * cada fila indica también el grupo al que pertenece.
 */
public final class PersonBalance {

    private final long groupId;
    @Nullable
    private final String groupName;
    private final long userId;
    private final String name;
    @Nullable
    private final String avatarUrl;
    private final long amountCents;

    /**
     * Crea el saldo con una persona.
     *
     * @param groupId grupo en el que se calcula
     * @param groupName nombre del grupo o null si se muestra dentro del propio grupo
     * @param userId id de la otra persona
     * @param name nombre de la otra persona para mostrar
     * @param avatarUrl ruta relativa de su foto de perfil o null si no tiene
     * @param amountCents positivo si te debe, negativo si le debes y 0 si estáis en paz
     */
    public PersonBalance(long groupId, @Nullable String groupName, long userId, String name,
            @Nullable String avatarUrl, long amountCents) {
        this.groupId = groupId;
        this.groupName = groupName;
        this.userId = userId;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.amountCents = amountCents;
    }

    /** Grupo en el que se calcula el saldo. */
    public long getGroupId() {
        return groupId;
    }

    /** Nombre del grupo o null si la fila se muestra dentro del grupo. */
    @Nullable
    public String getGroupName() {
        return groupName;
    }

    /** Id de la otra persona. */
    public long getUserId() {
        return userId;
    }

    /** Nombre de la otra persona para mostrar. */
    public String getName() {
        return name;
    }

    /** Ruta relativa de la foto de perfil o null si la persona no tiene. */
    @Nullable
    public String getAvatarUrl() {
        return avatarUrl;
    }

    /** Positivo: te debe; negativo: le debes; 0: estáis en paz. */
    public long getAmountCents() {
        return amountCents;
    }
}
