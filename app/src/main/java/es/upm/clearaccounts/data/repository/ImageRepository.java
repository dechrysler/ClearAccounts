package es.upm.clearaccounts.data.repository;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.remote.ApiErrors;
import es.upm.clearaccounts.data.remote.RetrofitClient;
import es.upm.clearaccounts.data.remote.dto.ImageUploadResponse;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Response;

/**
 * Sube imágenes (ticket, grupo, perfil) al backend con {@code POST /api/images}.
 * Antes de subirla, la foto se reduce y se comprime: una foto de cámara puede ocupar
 * varios MB y el servidor admite como máximo 5 MB.
 */
public final class ImageRepository {

    private static final String TAG = "ImageRepository";
    /** Lado mayor máximo de la imagen subida (especificación 6.14). */
    private static final int MAX_SIDE = 1280;
    private static final int JPEG_QUALITY = 80;

    private static ImageRepository instance;

    private final Context appContext;
    private final AppExecutors executors = AppExecutors.get();

    public static synchronized ImageRepository getInstance(Context context) {
        if (instance == null) {
            instance = new ImageRepository(context.getApplicationContext());
        }
        return instance;
    }

    private ImageRepository(Context appContext) {
        this.appContext = appContext;
    }

    /**
     * Comprime y sube una imagen (de la cámara o de la galería).
     * Devuelve en onSuccess la ruta relativa que da el servidor ("images/…jpg"), que es lo
     * que se guarda en el gasto, el grupo o el perfil.
     */
    public void upload(Uri source, RepositoryCallback<String> callback) {
        executors.io().execute(() -> {
            try {
                File jpeg = compressForUpload(source);
                RequestBody body = RequestBody.create(jpeg, MediaType.get("image/jpeg"));
                MultipartBody.Part part =
                        MultipartBody.Part.createFormData("file", jpeg.getName(), body);
                Response<ImageUploadResponse> response =
                        RetrofitClient.API.uploadImage(part).execute();
                ImageUploadResponse uploaded = response.body();
                // Borramos la copia temporal tanto si ha ido bien como si no.
                if (!jpeg.delete()) {
                    Log.w(TAG, "No se pudo borrar el temporal " + jpeg);
                }
                if (response.isSuccessful() && uploaded != null && uploaded.getUrl() != null) {
                    String url = uploaded.getUrl();
                    executors.main(() -> callback.onSuccess(url));
                } else {
                    String serverMessage = ApiErrors.message(response);
                    String message = serverMessage != null ? serverMessage
                            : appContext.getString(R.string.image_upload_error);
                    executors.main(() -> callback.onError(message));
                }
            } catch (IOException e) {
                Log.w(TAG, "No se pudo subir la imagen", e);
                String message = appContext.getString(R.string.image_upload_error);
                executors.main(() -> callback.onError(message));
            }
        });
    }

    /**
     * Reduce la imagen a {@value #MAX_SIDE} px como máximo y la guarda en JPEG.
     * ImageDecoder (API 28+) respeta la orientación EXIF de las fotos de la cámara.
     */
    private File compressForUpload(Uri source) throws IOException {
        ImageDecoder.Source src = ImageDecoder.createSource(appContext.getContentResolver(), source);
        Bitmap bitmap = ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
            int w = info.getSize().getWidth();
            int h = info.getSize().getHeight();
            float scale = Math.min(1f, (float) MAX_SIDE / Math.max(w, h));
            decoder.setTargetSize(Math.round(w * scale), Math.round(h * scale));
            // Bitmap en memoria normal (no de GPU) para poder comprimirlo después.
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });

        File dir = new File(appContext.getCacheDir(), "upload");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("No se pudo crear " + dir);
        }
        File out = new File(dir, "img_" + System.currentTimeMillis() + ".jpg");
        try (OutputStream os = new FileOutputStream(out)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, os);
        }
        return out;
    }
}
