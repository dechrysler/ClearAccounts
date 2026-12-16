package es.upm.clearaccounts.data.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.widget.ImageView;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Carga imágenes del servidor en segundo plano para no bloquear la interfaz.
 * Busca primero en memoria cache (LruCache), luego en disco (files/images) y si ambas fallan, 
 * las descarga del backend, guardándolas en disco y memoria para la próxima vez.
 */
public final class ImageLoader {

    private static final String TAG = "ImageLoader";
    private static ImageLoader instance;

    private final LruCache<String, Bitmap> memoryCache;
    private final File diskDir;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /**
     * Devuelve la instancia única de ImageLoader usando el contexto de aplicación.
     *
     * @param context cualquier contexto de Android
     * @return instancia compartida de ImageLoader
     */
    public static synchronized ImageLoader get(Context context) {
        if (instance == null) {
            instance = new ImageLoader(context.getApplicationContext());
        }
        return instance;
    }

    private ImageLoader(Context context) {
        // Dejamos reservado 1/8 de la memoria para cache de imagenes.
        int cacheKb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8);
        memoryCache = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };

        diskDir = new File(context.getFilesDir(), "images");
        if (!diskDir.exists() && !diskDir.mkdirs()) {
            Log.e(TAG, "No se pudo crear el directorio de imágenes: " + diskDir);
        }
    }

    /**
     * Carga en target la imagen indicada por path (ruta relativa del backend).
     * Es seguro llamarlo desde getView(): la lectura de disco y la descarga van en otro hilo.
     *
     * @param path ruta relativa de la imagen o null
     * @param target vista donde se pintará la imagen
     * @param placeholder recurso drawable mostrado mientras carga o si no hay imagen
     */
    public void load(@Nullable String path, ImageView target, @DrawableRes int placeholder) {
        // Guardamos la ruta en el tag para comprobar al terminar que la fila no se ha reutilizado.
        target.setTag(path);
        if (path == null || path.isEmpty()) {
            target.setImageResource(placeholder);
            return;
        }

        Bitmap cached = memoryCache.get(path);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }

        target.setImageResource(placeholder);
        executor.execute(() -> {
            Bitmap bitmap = loadFromDiskOrNetwork(path);
            mainHandler.post(() -> {
                if (bitmap != null && path.equals(target.getTag())) {
                    target.setImageBitmap(bitmap);
                }
            });
        });
    }

    /**
     * Devuelve el archivo local en files/images correspondiente a una ruta del servidor.
     * Conserva la extensión (.jpg / .png) para facilitar compartir el archivo con FileProvider.
     *
     * @param path ruta relativa de la imagen en el servidor
     * @return archivo local donde se guarda esa imagen
     */
    public File fileFor(String path) {
        String baseName = UUID.nameUUIDFromBytes(path.getBytes(StandardCharsets.UTF_8)).toString();
        String extension = extractExtension(path);
        return new File(diskDir, baseName + extension);
    }

    /**
     * Descarga una imagen a disco si aún no está, SIN pintarla. Lo usa la sincronización
     * para que las imágenes nuevas ya estén guardadas y se vean después sin conexión.
     * Es bloqueante: llamarlo solo desde un hilo en segundo plano.
     */
    public void prefetch(@Nullable String path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        File file = fileFor(path);
        if (!file.exists()) {
            download(ApiUrls.resolve(path), file);
        }
    }

    /** Borra las imágenes de memoria y de disco (al cerrar sesión). */
    public void clearAll() {
        memoryCache.evictAll();
        File[] files = diskDir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.delete()) {
                    Log.w(TAG, "No se pudo borrar " + file);
                }
            }
        }
    }

    @Nullable
    private Bitmap loadFromDiskOrNetwork(String path) {
        File file = fileFor(path);
        if (!file.exists() && !download(ApiUrls.resolve(path), file)) {
            return null;
        }

        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (bitmap != null) {
            memoryCache.put(path, bitmap);
        }
        return bitmap;
    }

    private boolean download(String url, File destination) {
        HttpURLConnection connection = null;
        File tmp = new File(destination.getPath() + ".tmp");
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);

            int code = connection.getResponseCode();
            if (code < 200 || code > 299) {
                return false;
            }

            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }

            // Escribimos primero en temporal y renombramos al final para evitar archivos corruptos.
            return tmp.renameTo(destination);
        } catch (IOException e) {
            Log.e(TAG, "Error descargando imagen: " + url, e);
            if (tmp.exists()) {
                tmp.delete();
            }
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String extractExtension(String path) {
        String lower = path.toLowerCase(Locale.US);
        if (lower.endsWith(".jpg")) {
            return ".jpg";
        }
        if (lower.endsWith(".png")) {
            return ".png";
        }
        return "";
    }
}
