package es.upm.clearaccounts.util;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import es.upm.clearaccounts.BuildConfig;

/** Utilidades de red: saber si hay conexión y si el backend está en la red local. */
public final class NetworkUtils {

    private NetworkUtils() {
    }

    /**
     * true si el móvil tiene una red con acceso a Internet. Necesita el permiso
     * ACCESS_NETWORK_STATE. Se usa para desactivar crear/editar sin conexión.
     */
    public static boolean isOnline(Context context) {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        if (cm == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /**
     * true si el backend (BuildConfig.API_BASE_URL) está en la red local: el emulador
     * (10.0.2.2), el propio dispositivo o una IP privada de la wifi (192.168.x.x, 10.x.x.x,
     * 172.16–31.x.x).
     */
    public static boolean isLocalBackend() {
        return isLocalNetworkHost(Uri.parse(BuildConfig.API_BASE_URL).getHost());
    }

    /** Comprueba si un host es de red local (ver {@link #isLocalBackend()}). */
    public static boolean isLocalNetworkHost(@Nullable String host) {
        if (host == null) {
            return false;
        }
        if ("localhost".equals(host) || host.startsWith("10.") || host.startsWith("192.168.")) {
            return true;
        }
        if (host.startsWith("172.")) {
            String[] parts = host.split("\\.");
            if (parts.length == 4) {
                try {
                    int second = Integer.parseInt(parts[1]);
                    return second >= 16 && second <= 31;
                } catch (NumberFormatException e) {
                    return false;
                }
            }
        }
        return false;
    }

    /**
     * true si hay que pedir el permiso ACCESS_LOCAL_NETWORK antes de llamar al backend:
     * desde Android 17 (API 37) las apps necesitan ese permiso para hablar con equipos de
     * la red local, que es donde corre nuestro backend durante el desarrollo.
     */
    public static boolean needsLocalNetworkPermission(Context context) {
        return isLocalBackend()
                && Build.VERSION.SDK_INT >= 37
                && ContextCompat.checkSelfPermission(context,
                        Manifest.permission.ACCESS_LOCAL_NETWORK)
                        != PackageManager.PERMISSION_GRANTED;
    }
}
