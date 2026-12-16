package es.upm.clearaccounts;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.os.Build;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import es.upm.clearaccounts.sync.JobUtils;
import android.net.Network;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.data.repository.SyncRepository;
import es.upm.clearaccounts.data.repository.SyncResult;
import es.upm.clearaccounts.session.SessionActions;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Pantalla principal: barra inferior con 4 Fragments (Inicio, Gastos, Grupos, Perfil).
 *
 * Además coordina el modo sin conexión:
 * - Al abrirse sincroniza con el servidor; al terminar, el fragment visible se recarga.
 * - Escucha los cambios de red (ConnectivityManager.NetworkCallback) para mostrar u ocultar
 *   el aviso «Sin conexión · datos de las HH:MM». Sin red, la app sigue mostrando lo que
 *   tiene guardado en SQLite.
 */
public class MainActivity extends AppCompatActivity {

    private TextView tvOfflineBanner;
    private ConnectivityManager connectivityManager;

    /**
     * Permiso de notificaciones (Android 13+), con la API moderna de resultados. Si se
     * deniega, la app funciona igual pero sin avisos.
     */
    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) {
                    Toast.makeText(this, R.string.notifications_denied, Toast.LENGTH_LONG).show();
                }
            });

    /** Avisos del sistema cuando aparece o desaparece la red (llegan en otro hilo). */
    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    runOnUiThread(() -> {
                        updateOfflineBanner();
                        // Al recuperar la conexión, nos ponemos al día.
                        syncNow(null);
                    });
                }

                @Override
                public void onLost(@NonNull Network network) {
                    runOnUiThread(MainActivity.this::updateOfflineBanner);
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });
        tvOfflineBanner = findViewById(R.id.tvOfflineBanner);
        connectivityManager = getSystemService(ConnectivityManager.class);

        //Localizamos la barra de navegacion inferior
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            Fragment fragment;

            if(id == R.id.nav_home) {
                fragment = new HomeFragment();
            } else if(id == R.id.nav_expenses){
                fragment = new ExpensesFragment();
            }else if(id == R.id.nav_groups){
                fragment = new GroupsFragment();
            }else if(id == R.id.nav_profile){
                fragment = new ProfileFragment();
            }else {
                return false;
            }
            showFragment(fragment);
            return true;
        });
        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
            // Primera apertura: descargamos las novedades del servidor.
            syncNow(null);
            askNotificationPermission();
        }
        // Actualizaciones automáticas cada 15 min con JobService (si ya estaba, no hace nada).
        JobUtils.schedulePeriodicSync(this);
    }

    private void askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        updateOfflineBanner();
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Siempre se desregistra en el método simétrico para no tener fugas de memoria.
        connectivityManager.unregisterNetworkCallback(networkCallback);
    }

    private void showFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }

    /**
     * Sincroniza ahora con el servidor (en segundo plano) y, al terminar, recarga el fragment
     * visible. Lo usan la apertura de la app, «deslizar hacia abajo» y «Sincronizar ahora».
     *
     * @param onDone se ejecuta al terminar (p. ej. para parar la animación de recarga); puede ser null
     */
    public void syncNow(@Nullable Runnable onDone) {
        SyncRepository.getInstance(this).sync(new RepositoryCallback<SyncResult>() {
            @Override
            public void onSuccess(SyncResult result) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (onDone != null) {
                    onDone.run();
                }
                if (result.getStatus() == SyncResult.Status.UNAUTHORIZED) {
                    // El token ha caducado o ya no es válido: volvemos al login.
                    Toast.makeText(MainActivity.this, R.string.session_expired,
                            Toast.LENGTH_LONG).show();
                    SessionActions.logout(MainActivity.this);
                    return;
                }
                if (result.getStatus() == SyncResult.Status.ERROR) {
                    Toast.makeText(MainActivity.this, R.string.sync_error,
                            Toast.LENGTH_SHORT).show();
                }
                updateOfflineBanner();
                refreshVisibleFragment();
            }

            @Override
            public void onError(String message) {
                if (onDone != null) {
                    onDone.run();
                }
            }
        });
    }

    /** Pide al fragment visible que vuelva a leer SQLite. */
    private void refreshVisibleFragment() {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (current instanceof Refreshable) {
            ((Refreshable) current).refresh();
        }
    }

    /** Muestra el aviso de «sin conexión» con la hora de los últimos datos guardados. */
    private void updateOfflineBanner() {
        if (NetworkUtils.isOnline(this)) {
            tvOfflineBanner.setVisibility(View.GONE);
            return;
        }
        long lastSync = SyncRepository.getInstance(this).getLastSyncAt();
        tvOfflineBanner.setText(lastSync > 0
                ? getString(R.string.offline_banner, DateUtils.formatDateTime(lastSync))
                : getString(R.string.offline_banner_never));
        tvOfflineBanner.setVisibility(View.VISIBLE);
    }

    /** Abre la pantalla de login limpiando la pila (la usa SessionActions). */
    public static Intent loginIntent(android.content.Context context) {
        Intent intent = new Intent(context, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        return intent;
    }
}
