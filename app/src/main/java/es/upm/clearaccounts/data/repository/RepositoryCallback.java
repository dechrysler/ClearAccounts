package es.upm.clearaccounts.data.repository;

/**
 * Callback con el resultado de una operación asíncrona de un repositorio.
 * Sus métodos se invocan siempre en el hilo principal.
 *
 * @param <T> tipo del dato devuelto cuando la operación sale bien
 */
public interface RepositoryCallback<T> {

    /**
     * Se llama cuando la operación termina correctamente.
     *
     * @param result dato obtenido
     */
    void onSuccess(T result);

    /**
     * Se llama cuando ocurre un error de red, servidor o validación.
     *
     * @param message mensaje listo para mostrar al usuario
     */
    void onError(String message);
}
