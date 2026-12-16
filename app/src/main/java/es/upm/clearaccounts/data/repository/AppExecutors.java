package es.upm.clearaccounts.data.repository;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Se encarga de gestionar los hilos de la aplicación para separar trabajo en segundo plano y UI.
 * Las operaciones de Red y SQLite corren siempre en io()
 */
public final class AppExecutors {

    private static final AppExecutors INSTANCE = new AppExecutors();

    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AppExecutors() {
    }

    /** Devuelve la instancia única de AppExecutors. */
    public static AppExecutors get() {
        return INSTANCE;
    }

    /** Devuelve el executor para llamadas de red y consultas SQLite. */
    public ExecutorService io() {
        return io;
    }

    /**
     * Ejecuta una tarea en el hilo principal de Android.
     *
     * @param task código que actualiza las vistas
     */
    public void main(Runnable task) {
        mainHandler.post(task);
    }
}
