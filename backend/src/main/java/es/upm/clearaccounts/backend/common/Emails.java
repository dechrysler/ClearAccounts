package es.upm.clearaccounts.backend.common;

import java.util.Locale;

/**
 * Normalización de correos, en un solo sitio para que todos los DTOs la hagan igual.
 */
public final class Emails {

    private Emails() {
    }

    /**
     * Quita los espacios de los extremos y pasa a minúsculas, porque PostgreSQL compara el
     * texto distinguiendo mayúsculas y {@code Ana@x.com} y {@code ana@x.com} deben ser la
     * misma cuenta.
     *
     * @param email correo tal como llega en el JSON (puede ser null: de eso se queja
     *              {@code @NotBlank}).
     * @return el correo normalizado, o null.
     */
    public static String normalize(String email) {
        // Locale.ROOT: que el resultado no dependa del idioma del servidor (en turco, "I" → "ı").
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

}
