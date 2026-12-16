package es.upm.clearaccounts;

/**
 * Lo implementan los Fragments de MainActivity que muestran datos de SQLite.
 * Cuando termina una sincronización, MainActivity llama a {@link #refresh()} en el
 * fragment visible para que vuelva a leer la base de datos y pinte los datos nuevos.
 */
public interface Refreshable {

    /** Vuelve a cargar los datos desde SQLite. */
    void refresh();
}
