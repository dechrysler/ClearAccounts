# Hilos, repositorios y callbacks

Sesiones 6 (hilos) y 8b (executor + repositorio). La UI nunca habla con Retrofit ni con SQL: habla con un repositorio.

## AppExecutors

```java
/** Hilos compartidos: uno para trabajo en segundo plano y otro para volver al hilo principal. */
public final class AppExecutors {
    private static final AppExecutors INSTANCE = new AppExecutors();

    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AppExecutors() { }

    public static AppExecutors get() { return INSTANCE; }

    /** Para red y base de datos. */
    public ExecutorService io() { return io; }

    /** Ejecuta en el hilo principal (el único que puede tocar las vistas). */
    public void main(Runnable task) { mainHandler.post(task); }
}
```

## RepositoryCallback

```java
/** Resultado de una operación de un repositorio. Se llama SIEMPRE en el hilo principal. */
public interface RepositoryCallback<T> {
    void onSuccess(T result);
    void onError(String message);
}
```

## Repositorio

```java
public final class ExpenseRepository {
    private static ExpenseRepository instance;

    private final Context appContext;
    private final ExpenseDao expenseDao;
    private final AppExecutors executors = AppExecutors.get();

    /** Una sola instancia, con el contexto de la aplicación (nunca el de una Activity). */
    public static synchronized ExpenseRepository getInstance(Context context) {
        if (instance == null) instance = new ExpenseRepository(context.getApplicationContext());
        return instance;
    }

    private ExpenseRepository(Context appContext) {
        this.appContext = appContext;
        this.expenseDao = new SQLiteExpenseDao(ClearAccountsDbHelper.getInstance(appContext));
    }

    /** Lectura: siempre de SQLite, así funciona sin conexión. */
    public void getExpensesOfMonth(long myUserId, int year, int month, RepositoryCallback<List<Expense>> callback) {
        executors.io().execute(() -> {
            List<Expense> result = expenseDao.getOfMonth(myUserId, year, month);
            executors.main(() -> callback.onSuccess(result));
        });
    }

    /** Escritura: primero el servidor y, si va bien, se guarda la respuesta en SQLite. */
    public void createExpense(ExpenseRequest request, RepositoryCallback<Expense> callback) {
        executors.io().execute(() -> {
            try {
                Response<Expense> response = RetrofitClient.API.createExpense(request).execute();
                if (response.isSuccessful() && response.body() != null) {
                    Expense saved = response.body();
                    expenseDao.upsert(saved);
                    executors.main(() -> callback.onSuccess(saved));
                } else {
                    String serverMessage = ApiErrors.message(response);
                    String message = serverMessage != null ? serverMessage
                            : appContext.getString(R.string.error_server);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                executors.main(() -> callback.onError(appContext.getString(R.string.error_no_connection)));
            }
        });
    }
}
```

## Uso desde la UI

```java
// En un Fragment
ExpenseRepository.getInstance(requireContext()).getExpensesOfMonth(myUserId, year, month,
        new RepositoryCallback<List<Expense>>() {
            @Override
            public void onSuccess(List<Expense> result) {
                if (!isAdded()) return; // el fragment ya no está en pantalla
                expenses.clear();
                expenses.addAll(result);
                adapter.notifyDataSetChanged();
                progressBar.setVisibility(View.GONE);
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                progressBar.setVisibility(View.GONE);
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        });
```

En una Activity, la primera línea de cada callback es `if (isFinishing() || isDestroyed()) return;`.

## ¿Hay conexión?

```java
/** true si hay red con acceso a Internet. Necesita el permiso ACCESS_NETWORK_STATE. */
public static boolean isOnline(Context context) {
    ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
    NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
    return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
}
```

Úsalo para desactivar los botones de crear, editar y borrar cuando no hay conexión (especificación 6.9).
