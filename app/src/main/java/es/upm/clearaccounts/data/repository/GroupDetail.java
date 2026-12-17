package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

import java.util.List;

import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.domain.BalanceCalculator;

/** Todo lo que muestra la pantalla de un grupo, ya calculado y con los nombres resueltos. */
public final class GroupDetail {

    /** Un miembro del grupo con su nombre para mostrar («Tú» para mí) y su foto de perfil. */
    public static final class Member {
        private final long userId;
        private final String name;
        /** Ruta relativa de la foto de perfil en el servidor; null si no tiene. */
        @Nullable
        private final String avatarUrl;

        /** Constructor sin foto de perfil (equivale a avatarUrl = null). */
        public Member(long userId, String name) {
            this(userId, name, null);
        }

        public Member(long userId, String name, @Nullable String avatarUrl) {
            this.userId = userId;
            this.name = name;
            this.avatarUrl = avatarUrl;
        }

        public long getUserId() {
            return userId;
        }

        public String getName() {
            return name;
        }

        /** Ruta relativa de la foto de perfil o null si el usuario no tiene. */
        @Nullable
        public String getAvatarUrl() {
            return avatarUrl;
        }

        /** Lo que se ve en los desplegables (ArrayAdapter usa toString()). */
        @Override
        public String toString() {
            return name;
        }
    }

    /** Pago sugerido con los nombres: «Ana → Pablo · 20,00 €». */
    public static final class Debt {
        private final BalanceCalculator.Transfer transfer;
        private final String fromName;
        private final String toName;

        public Debt(BalanceCalculator.Transfer transfer, String fromName, String toName) {
            this.transfer = transfer;
            this.fromName = fromName;
            this.toName = toName;
        }

        public BalanceCalculator.Transfer getTransfer() {
            return transfer;
        }

        public String getFromName() {
            return fromName;
        }

        public String getToName() {
            return toName;
        }
    }

    private final Group group;
    private final List<Member> members;
    private final List<ExpenseRow> expenses;
    private final List<Debt> debts;
    private final long totalCents;
    private final long myBalanceCents;
    private final boolean createdByMe;
    private final boolean coOwnerMe;

    public GroupDetail(Group group, List<Member> members, List<ExpenseRow> expenses,
            List<Debt> debts, long totalCents, long myBalanceCents, boolean createdByMe,
            boolean coOwnerMe) {
        this.group = group;
        this.members = members;
        this.expenses = expenses;
        this.debts = debts;
        this.totalCents = totalCents;
        this.myBalanceCents = myBalanceCents;
        this.createdByMe = createdByMe;
        this.coOwnerMe = coOwnerMe;
    }

    public Group getGroup() {
        return group;
    }

    public List<Member> getMembers() {
        return members;
    }

    /** Gastos del grupo (filas de la lista). */
    public List<ExpenseRow> getExpenses() {
        return expenses;
    }

    /** Pagos sugeridos tras simplificar las deudas. */
    public List<Debt> getDebts() {
        return debts;
    }

    /** Total gastado en el grupo. */
    public long getTotalCents() {
        return totalCents;
    }

    public long getMyBalanceCents() {
        return myBalanceCents;
    }

    /** Soy el creador del grupo (único que puede nombrar o quitar al copropietario). */
    public boolean isCreatedByMe() {
        return createdByMe;
    }

    /** Id del copropietario del grupo o null si no tiene. */
    @Nullable
    public Long getCoOwnerId() {
        return group.getCoOwnerId();
    }

    /** Soy el copropietario del grupo. */
    public boolean isCoOwnerMe() {
        return coOwnerMe;
    }

    /** Puedo editar el grupo (nombre, tipo e imagen): soy el creador o el copropietario. */
    public boolean canEdit() {
        return createdByMe || coOwnerMe;
    }
}
