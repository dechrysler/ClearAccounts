package es.upm.clearaccounts.data.repository;

import java.util.Collections;
import java.util.List;

import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.Settlement;

/**
 * Resultado de una sincronización.
 *
 * Además de decir si ha ido bien, guarda lo que ha llegado NUEVO y es de interés para el
 * usuario (gastos compartidos y liquidaciones registrados por OTRA persona), que es lo que
 * después se convierte en notificaciones.
 */
public final class SyncResult {

    /** Cómo ha terminado la sincronización. */
    public enum Status {
        /** Datos descargados y guardados en SQLite. */
        OK,
        /** Sin conexión o servidor caído: la app sigue mostrando lo que ya tenía. */
        NO_CONNECTION,
        /** El token ya no es válido (401): hay que volver a iniciar sesión. */
        UNAUTHORIZED,
        /** Otro error del servidor. */
        ERROR
    }

    private final Status status;
    private final List<Expense> newSharedExpenses;
    private final List<Settlement> newSettlements;

    public SyncResult(Status status, List<Expense> newSharedExpenses,
            List<Settlement> newSettlements) {
        this.status = status;
        this.newSharedExpenses = newSharedExpenses;
        this.newSettlements = newSettlements;
    }

    /** Resultado sin novedades (para errores). */
    public static SyncResult of(Status status) {
        return new SyncResult(status, Collections.emptyList(), Collections.emptyList());
    }

    public Status getStatus() {
        return status;
    }

    public boolean isOk() {
        return status == Status.OK;
    }

    /** Gastos compartidos nuevos, creados por otro, en los que tengo parte. */
    public List<Expense> getNewSharedExpenses() {
        return newSharedExpenses;
    }

    /** Liquidaciones nuevas, registradas por otro, en las que pago o cobro. */
    public List<Settlement> getNewSettlements() {
        return newSettlements;
    }
}
