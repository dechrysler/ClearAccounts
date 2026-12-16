package es.upm.clearaccounts.util;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultCaller;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;

import es.upm.clearaccounts.R;

/**
 * Obtiene una foto de la CÁMARA (sensor del opcional «usar un sensor adicional») o de la
 * GALERÍA, con la API moderna de resultados (registerForActivityResult, sesión 10).
 *
 * - Cámara: se pide el permiso CAMERA en tiempo de ejecución y se abre la app de cámara del
 *   sistema (ActivityResultContracts.TakePicture), que guarda la foto en un archivo nuestro
 *   de cache/camera compartido mediante FileProvider.
 * - Galería: Photo Picker del sistema (PickVisualMedia), que NO necesita permisos.
 *
 * Hay que crearlo como CAMPO de la Activity o del Fragment (antes de onCreate), porque los
 * ActivityResultLauncher deben registrarse antes de que la pantalla arranque.
 */
public final class PhotoPicker {

    /** Recibe la foto elegida. */
    public interface Callback {
        void onPhoto(Uri uri);
    }

    private static final String TAG = "PhotoPicker";
    private static final String STATE_CAMERA_URI = "photo_picker_camera_uri";

    /** Pantalla que pidió la última foto (para permisos, diálogos y la caché). */
    @Nullable
    private Activity activity;
    /** Archivo donde la cámara deja la foto; se guarda en el estado por si Android recrea la pantalla. */
    @Nullable
    private Uri pendingCameraUri;

    private final ActivityResultLauncher<Uri> takePictureLauncher;
    private final ActivityResultLauncher<String> cameraPermissionLauncher;
    private final ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher;

    /**
     * @param caller la Activity o el Fragment que muestra el resultado (ambos registran
     *               launchers con registerForActivityResult)
     */
    public PhotoPicker(ActivityResultCaller caller, Callback callback) {
        takePictureLauncher = caller.registerForActivityResult(
                new ActivityResultContracts.TakePicture(), success -> {
                    if (Boolean.TRUE.equals(success) && pendingCameraUri != null) {
                        callback.onPhoto(pendingCameraUri);
                    }
                });

        cameraPermissionLauncher = caller.registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (activity == null) {
                        return;
                    }
                    if (granted) {
                        launchCamera();
                    } else {
                        Toast.makeText(activity, R.string.group_camera_permission_denied,
                                Toast.LENGTH_LONG).show();
                    }
                });

        pickImageLauncher = caller.registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(), uri -> {
                    if (uri != null) {
                        callback.onPhoto(uri);
                    }
                });
    }

    /**
     * Abre la cámara. Primero comprueba el permiso CAMERA: como el manifest lo declara,
     * abrir la cámara sin tenerlo concedido lanzaría SecurityException.
     */
    public void takePhoto(Activity activity) {
        this.activity = activity;
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchCamera();
        } else if (activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            // Ya lo denegó una vez: explicamos para qué hace falta antes de volver a pedirlo.
            new MaterialAlertDialogBuilder(activity)
                    .setMessage(R.string.camera_rationale)
                    .setPositiveButton(android.R.string.ok, (d, w) ->
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    /** Abre el selector de fotos del sistema (solo imágenes). */
    public void pickFromGallery() {
        pickImageLauncher.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build());
    }

    private void launchCamera() {
        if (activity == null) {
            return;
        }
        File dir = new File(activity.getCacheDir(), "camera");
        if (!dir.exists() && !dir.mkdirs()) {
            Log.e(TAG, "No se pudo crear " + dir);
            return;
        }
        File file = new File(dir, "photo_" + System.currentTimeMillis() + ".jpg");
        // La cámara es OTRA app: necesita una URI content:// de nuestro FileProvider.
        pendingCameraUri = FileProvider.getUriForFile(activity,
                activity.getPackageName() + ".fileprovider", file);
        try {
            takePictureLauncher.launch(pendingCameraUri);
        } catch (android.content.ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.group_camera_error, Toast.LENGTH_SHORT).show();
        }
    }

    /** Llamar desde onSaveInstanceState. */
    public void saveState(Bundle outState) {
        if (pendingCameraUri != null) {
            outState.putString(STATE_CAMERA_URI, pendingCameraUri.toString());
        }
    }

    /** Llamar desde onCreate / onViewCreated. */
    public void restoreState(@Nullable Bundle savedInstanceState) {
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_CAMERA_URI)) {
            pendingCameraUri = Uri.parse(savedInstanceState.getString(STATE_CAMERA_URI));
        }
    }
}
