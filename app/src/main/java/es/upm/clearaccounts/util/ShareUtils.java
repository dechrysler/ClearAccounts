package es.upm.clearaccounts.util;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Compartir con otras apps mediante Intents implícitos (sesión 4 del curso).
 * - Texto: ACTION_SEND con text/plain (requisito mínimo «compartir datos de texto»).
 * - Imagen: ACTION_SEND con image/* y una URI de FileProvider (opcional «compartir
 *   contenido multimedia»).
 */
public final class ShareUtils {

    private ShareUtils() {
    }

    /** Abre el selector del sistema (WhatsApp, Gmail…) para compartir un texto. */
    public static void shareText(Activity activity, String text) {
        Intent send = new Intent();
        send.setAction(Intent.ACTION_SEND);
        send.putExtra(Intent.EXTRA_TEXT, text);
        send.setType("text/plain");
        activity.startActivity(Intent.createChooser(send, null));
    }

    /**
     * Comparte una imagen. Otra app no puede leer los archivos privados de la nuestra, así
     * que FileProvider crea una URI content:// temporal y FLAG_GRANT_READ_URI_PERMISSION le
     * da permiso de lectura SOLO a la app que recibe el Intent.
     *
     * @param image archivo ya copiado en cache/shared/ (ver {@link #copyToShared})
     */
    public static void shareImage(Activity activity, File image, String text) {
        Uri uri = FileProvider.getUriForFile(activity,
                activity.getPackageName() + ".fileprovider", image);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("image/*");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_TEXT, text);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(Intent.createChooser(send, null));
    }

    /**
     * Copia una imagen guardada (files/images, privada) a cache/shared/, la carpeta que
     * FileProvider expone (res/xml/file_paths.xml). Hacerlo en segundo plano.
     */
    public static File copyToShared(Context context, File source, String name) throws IOException {
        File dir = new File(context.getCacheDir(), "shared");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("No se pudo crear " + dir);
        }
        File target = new File(dir, name);
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return target;
    }
}
