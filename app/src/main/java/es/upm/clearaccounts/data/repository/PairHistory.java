package es.upm.clearaccounts.data.repository;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Historial entre dos miembros de un grupo (F24): el saldo directo con la otra persona y
 * los gastos y pagos que lo forman, ordenados del más reciente al más antiguo.
 *
 * Cada importe de la lista lleva el signo con que cuenta en el saldo, así que la suma de
 * todos los importes es igual al saldo con esa persona.
 */
public final class PairHistory {

    /** Tipo de movimiento del historial: un gasto compartido o un pago entre los dos. */
    public enum Type {
        EXPENSE,
        SETTLEMENT
    }

    /** Un movimiento del historial entre dos personas, ya preparado para pintar. */
    public static final class Item {

        private final Type type;
        private final long id;
        private final String date;
        private final String title;
        private final String subtitle;
        private final long amountCents;
        private final boolean createdByMe;
        @Nullable
        private final String imagePath;

        /**
         * Crea un movimiento del historial.
         *
         * @param type si es un gasto o un pago
         * @param id id real del gasto o del pago (para abrir su detalle o borrarlo)
         * @param date fecha en formato yyyy-MM-dd
         * @param title concepto del gasto o «Le pagaste» / «Te pagó»
         * @param subtitle explicación de la parte o la nota del pago (puede estar vacío)
         * @param amountCents importe con signo: positivo suma al saldo y negativo resta
         * @param createdByMe si lo registré yo (en F25 sirve para permitir borrar un pago)
         * @param imagePath ruta de la imagen (ticket o icono de categoría) o null en pagos
         */
        public Item(Type type, long id, String date, String title, String subtitle,
                long amountCents, boolean createdByMe, @Nullable String imagePath) {
            this.type = type;
            this.id = id;
            this.date = date;
            this.title = title;
            this.subtitle = subtitle;
            this.amountCents = amountCents;
            this.createdByMe = createdByMe;
            this.imagePath = imagePath;
        }

        /** Indica si el movimiento es un gasto o un pago. */
        public Type getType() {
            return type;
        }

        /** Id real del gasto o del pago. */
        public long getId() {
            return id;
        }

        /** Fecha del movimiento en formato yyyy-MM-dd. */
        public String getDate() {
            return date;
        }

        /** Concepto del gasto o «Le pagaste» / «Te pagó». */
        public String getTitle() {
            return title;
        }

        /** Subrayado del movimiento; puede ser vacío (pago sin nota). */
        public String getSubtitle() {
            return subtitle;
        }

        /** Importe con signo con que cuenta en el saldo entre los dos. */
        public long getAmountCents() {
            return amountCents;
        }

        /** Indica si el movimiento lo registré yo. */
        public boolean isCreatedByMe() {
            return createdByMe;
        }

        /** Imagen del gasto (ticket o icono de categoría) o null en los pagos. */
        @Nullable
        public String getImagePath() {
            return imagePath;
        }
    }

    private final String otherName;
    private final long balanceCents;
    private final List<Item> items;

    /**
     * Crea el historial entre dos personas.
     *
     * @param otherName nombre de la otra persona para mostrar
     * @param balanceCents saldo con la otra persona (positivo: te debe; negativo: le debes)
     * @param items movimientos ordenados por fecha descendente
     */
    public PairHistory(String otherName, long balanceCents, List<Item> items) {
        this.otherName = otherName;
        this.balanceCents = balanceCents;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
    }

    /** Nombre de la otra persona para mostrar. */
    public String getOtherName() {
        return otherName;
    }

    /** Positivo: te debe; negativo: le debes; 0: estáis en paz. */
    public long getBalanceCents() {
        return balanceCents;
    }

    /** Movimientos del más reciente al más antiguo. */
    public List<Item> getItems() {
        return items;
    }
}
