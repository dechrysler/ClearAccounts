package es.upm.clearaccounts.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Conversión de fechas entre el formato del backend ("yyyy-MM-dd") y el que se muestra
 * («01/12/2026»). Las fechas de gasto son solo día, sin hora ni zona horaria.
 */
public final class DateUtils {

    private static final Locale ES = new Locale("es", "ES");

    private DateUtils() {
    }

    /** "2026-12-01" → "01/12/2026". Si el texto no tiene el formato esperado, lo devuelve tal cual. */
    public static String formatShort(String isoDate) {
        if (isoDate == null || isoDate.length() != 10) {
            return isoDate == null ? "" : isoDate;
        }
        return isoDate.substring(8, 10) + "/" + isoDate.substring(5, 7) + "/" + isoDate.substring(0, 4);
    }

    /** Calendar → "2026-12-01" (formato que espera el backend). */
    public static String toIso(Calendar calendar) {
        return String.format(Locale.US, "%04d-%02d-%02d", calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH));
    }

    /** "2026-12-01" → Calendar (si no se puede leer, hoy). */
    public static Calendar fromIso(String isoDate) {
        Calendar calendar = Calendar.getInstance();
        try {
            calendar.set(Integer.parseInt(isoDate.substring(0, 4)),
                    Integer.parseInt(isoDate.substring(5, 7)) - 1,
                    Integer.parseInt(isoDate.substring(8, 10)));
        } catch (RuntimeException e) {
            // Fecha mal formada: nos quedamos con hoy.
        }
        return calendar;
    }

    /** Calendar → "2026-12" (clave de mes para filtrar). */
    public static String yearMonth(Calendar calendar) {
        return String.format(Locale.US, "%04d-%02d", calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1);
    }

    /** Calendar → «diciembre 2026». */
    public static String monthLabel(Calendar calendar) {
        return new SimpleDateFormat("LLLL yyyy", ES).format(calendar.getTime());
    }

    /** Hora en ms → «18:42» (para «datos de las 18:42»). */
    public static String formatTime(long millis) {
        return new SimpleDateFormat("HH:mm", ES).format(new Date(millis));
    }

    /** Hora en ms → «16/12/2026 18:42». */
    public static String formatDateTime(long millis) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", ES).format(new Date(millis));
    }
}
