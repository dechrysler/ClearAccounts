package es.upm.clearaccounts.util;

import androidx.annotation.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Códigos de invitación a un grupo (especificación 6.8): 6 dígitos.
 * El mismo código viaja escrito a mano, dentro de un QR o al final de un enlace
 * (clearaccounts://join/123456).
 */
public final class InviteCodes {

    /** Esquema del enlace de invitación que abre la app (F19). */
    public static final String LINK_PREFIX = "clearaccounts://join/";

    private static final Pattern CODE_AT_END = Pattern.compile("(\\d{6})$");

    private InviteCodes() {
    }

    /** true si el texto es exactamente un código de 6 dígitos. */
    public static boolean isValid(String code) {
        return code != null && code.matches("\\d{6}");
    }

    /**
     * Extrae el código de lo que haya escaneado el QR o de un enlace: acepta el código
     * solo o cualquier texto que termine en el código. Devuelve null si no hay código.
     */
    @Nullable
    public static String extract(@Nullable String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = CODE_AT_END.matcher(text.trim());
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Enlace de invitación para un código. */
    public static String link(String code) {
        return LINK_PREFIX + code;
    }
}
