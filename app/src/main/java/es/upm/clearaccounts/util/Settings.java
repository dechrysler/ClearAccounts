package es.upm.clearaccounts.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Preferencias del usuario guardadas en SharedPreferences (sesión 8a): qué notificaciones
 * quiere recibir y el tema (claro, oscuro o el del sistema). Se cambian en Perfil.
 */
public final class Settings {

    private static final String PREFS_NAME = "settings_prefs";
    private static final String KEY_NOTIFY_SHARED = "notify_shared_expenses";
    private static final String KEY_NOTIFY_SETTLEMENTS = "notify_settlements";
    private static final String KEY_THEME = "theme_mode";

    private Settings() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean notifySharedExpenses(Context context) {
        return prefs(context).getBoolean(KEY_NOTIFY_SHARED, true);
    }

    public static void setNotifySharedExpenses(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_NOTIFY_SHARED, value).apply();
    }

    public static boolean notifySettlements(Context context) {
        return prefs(context).getBoolean(KEY_NOTIFY_SETTLEMENTS, true);
    }

    public static void setNotifySettlements(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_NOTIFY_SETTLEMENTS, value).apply();
    }

    /** Modo de tema: AppCompatDelegate.MODE_NIGHT_NO / _YES / _FOLLOW_SYSTEM (por defecto). */
    public static int themeMode(Context context) {
        return prefs(context).getInt(KEY_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    /** Guarda el tema y lo aplica a toda la app (las Activities se recrean solas). */
    public static void setThemeMode(Context context, int mode) {
        prefs(context).edit().putInt(KEY_THEME, mode).apply();
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    /** Borra las preferencias (al cerrar sesión), salvo el tema, que es del dispositivo. */
    public static void clearUserPrefs(Context context) {
        int theme = themeMode(context);
        prefs(context).edit().clear().putInt(KEY_THEME, theme).apply();
    }
}
