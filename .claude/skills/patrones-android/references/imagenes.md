# Imágenes: descarga, caché y subida

Sesiones 1 (HttpURLConnection), 7 (imágenes en la lista, nunca en `getView()`) y 8a (archivos internos). Las imágenes descargadas se guardan en disco para que se vean sin conexión (navegación offline).

El backend devuelve **rutas relativas** (`images/9be2d0.jpg`). Para descargarlas se les pone delante la URL del servidor:

```java
package es.upm.clearaccounts.data.image;

public final class ApiUrls {
    private ApiUrls() { }

    /** "images/abc.jpg" → "http://10.0.2.2:8080/images/abc.jpg" (o la URL de local.properties). */
    public static String resolve(String path) {
        if (path.startsWith("http://") || path.startsWith("https://")) return path;
        return BuildConfig.API_BASE_URL + (path.startsWith("/") ? path.substring(1) : path);
    }
}
```

## ImageLoader

```java
/**
 * Carga imágenes del servidor sin bloquear la interfaz.
 * Busca en: memoria (LruCache) → disco (files/images) → red. Lo descargado se guarda en disco,
 * así las imágenes también se ven sin conexión.
 */
public final class ImageLoader {
    private static final String TAG = "ImageLoader";
    private static ImageLoader instance;

    private final LruCache<String, Bitmap> memoryCache;
    private final File diskDir;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static synchronized ImageLoader get(Context context) {
        if (instance == null) instance = new ImageLoader(context.getApplicationContext());
        return instance;
    }

    private ImageLoader(Context context) {
        int cacheKb = (int) (Runtime.getRuntime().maxMemory() / 1024 / 8); // 1/8 de la memoria de la app
        memoryCache = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };
        diskDir = new File(context.getFilesDir(), "images");
        if (!diskDir.exists() && !diskDir.mkdirs()) Log.e(TAG, "No se pudo crear " + diskDir);
    }

    /**
     * Pinta en target la imagen de path (ruta relativa del backend). Se puede llamar desde getView():
     * la descarga ocurre en otro hilo.
     */
    public void load(@Nullable String path, ImageView target, @DrawableRes int placeholder) {
        target.setTag(path); // para saber, al terminar, si la vista sigue mostrando esta imagen
        if (path == null) {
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
                // La fila del ListView puede haberse reutilizado para otro elemento mientras descargábamos
                if (bitmap != null && path.equals(target.getTag())) target.setImageBitmap(bitmap);
            });
        });
    }

    @Nullable
    private Bitmap loadFromDiskOrNetwork(String path) {
        File file = fileFor(path);
        if (!file.exists() && !download(ApiUrls.resolve(path), file)) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        if (bitmap != null) memoryCache.put(path, bitmap);
        return bitmap;
    }

    /** Archivo local de una ruta: siempre el mismo nombre para la misma ruta. */
    public File fileFor(String path) {
        String name = UUID.nameUUIDFromBytes(path.getBytes(StandardCharsets.UTF_8)).toString();
        return new File(diskDir, name);
    }

    /** Descarga con HttpURLConnection (como en la sesión 1) a un temporal y lo renombra al terminar. */
    private boolean download(String url, File destination) {
        HttpURLConnection connection = null;
        File tmp = new File(destination.getPath() + ".tmp");
        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            int code = connection.getResponseCode();
            if (code < 200 || code > 299) return false;
            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            return tmp.renameTo(destination);
        } catch (IOException e) {
            Log.e(TAG, "Error descargando " + url, e);
            return false;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
```

Para que el modo offline sea completo, `SyncRepository.prefetchImages` llama en segundo plano a `prefetch(path)` (misma lógica sin pintar nada) para las imágenes nuevas: iconos de categoría, imagen de grupo, ticket y avatar. Al cerrar sesión, `ImageLoader.clearAll()` borra la caché de memoria y los archivos de disco.

## Reducir una foto antes de subirla

La subida real es `ImageRepository.upload(Uri, RepositoryCallback<String>)` (paquete `data/repository`): comprime la imagen en un executor y la envía a `POST /api/images`. La compresión es esta (método privado `compressForUpload` de `ImageRepository`):

```java
private File compressForUpload(Uri source) throws IOException {
    ImageDecoder.Source src = ImageDecoder.createSource(appContext.getContentResolver(), source);
    Bitmap bitmap = ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
        int w = info.getSize().getWidth();
        int h = info.getSize().getHeight();
        float scale = Math.min(1f, (float) MAX_SIDE / Math.max(w, h));
        decoder.setTargetSize(Math.round(w * scale), Math.round(h * scale));
        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE); // para poder comprimirlo después
    });

    File dir = new File(appContext.getCacheDir(), "upload");
    if (!dir.exists() && !dir.mkdirs()) throw new IOException("No se pudo crear " + dir);
    File out = new File(dir, "img_" + System.currentTimeMillis() + ".jpg");
    try (OutputStream os = new FileOutputStream(out)) {
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, os);
    }
    return out;
}
```

- `ImageDecoder` (API 28+) respeta la orientación EXIF de las fotos de la cámara.
- Elegir la foto: `util/PhotoPicker` (cámara con `ActivityResultContracts.TakePicture` y archivo en `cache/camera/`; galería con `PickVisualMedia`). Conserva la URI al girar la pantalla.
- La subida (`POST /api/images`) está en [red-retrofit.md](red-retrofit.md#subir-una-imagen-multipart). Compartir una foto (F15) la copia a `cache/shared/` y la comparte con `ShareUtils.shareImage` y `FileProvider`.
