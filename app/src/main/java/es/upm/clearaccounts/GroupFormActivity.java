package es.upm.clearaccounts;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;
import com.google.android.material.button.MaterialButton;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.pm.PackageManager;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;

import android.content.Intent;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.GroupType;
import es.upm.clearaccounts.data.remote.dto.GroupRequest;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.ImageRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.util.NetworkUtils;
/**
 * Crear o editar un grupo (F08): nombre, tipo e imagen (galería o cámara).
 * Al guardar, la imagen se sube al servidor y el grupo se crea o actualiza allí.
 */
public class GroupFormActivity extends AppCompatActivity {

    /** Extra: id del grupo a editar (si no viene, es un grupo nuevo). */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";

    /** 0 = grupo nuevo. */
    private long groupId;
    /** Imagen que ya tenía el grupo en el servidor (al editar). */
    private String currentImageUrl;
    private MaterialButton btnSaveGroup;
    private EditText etGroupName;
    private Spinner spGroupType;
    // Códigos del contrato, en el mismo orden que los tipos del desplegable.
    private static final String[] GROUP_TYPE_CODES = {
            "TRIP", "COUPLE", "HOME", "FRIENDS", "OTHER"
    };
    private static final String TAG = "GroupFormActivity";
    private static final String STATE_GROUP_IMAGE_URI = "group_image_uri";

    private Uri selectedGroupImageUri;
    private ImageView imgGroupPhoto;
    private View groupPhotoPlaceholder;

    // La lectura de la imagen se realiza fuera del hilo de la interfaz.
    private final ExecutorService imageExecutor =
            Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<PickVisualMediaRequest> pickImageLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.PickVisualMedia(),
                    uri -> {
                        // Al cancelar recibimos null y conservamos la imagen anterior.
                        if (uri != null) {
                            showGroupImage(uri);
                        }
                    });
    private static final String STATE_CAMERA_PHOTO_URI = "camera_photo_uri";

    // Archivo donde la cámara escribirá la foto pendiente.
    private Uri cameraPhotoUri;

    private final ActivityResultLauncher<Uri> takePictureLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.TakePicture(),
                    success -> {
                        if (Boolean.TRUE.equals(success) && cameraPhotoUri != null) {
                            showGroupImage(cameraPhotoUri);
                        }

                        // Al cancelar conservamos la imagen que ya se mostraba.
                        cameraPhotoUri = null;
                    });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    granted -> {
                        if (granted) {
                            launchGroupCamera();
                        } else {
                            Toast.makeText(
                                    this,
                                    R.string.group_camera_permission_denied,
                                    Toast.LENGTH_SHORT
                            ).show();
                        }
                    });
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_group_form);

        // Adaptamos el contenedor a las barras del sistema.
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom);

                    return insets;
                });
        // Localizamos los campos del formulario.
        etGroupName = findViewById(R.id.etGroupName);
        spGroupType = findViewById(R.id.spGroupType);

        btnSaveGroup = findViewById(R.id.btnSaveGroup);

        // Modo edición: llega el id del grupo (solo lo abre su creador).
        groupId = getIntent().getLongExtra(EXTRA_GROUP_ID, 0L);
        if (groupId > 0) {
            ((android.widget.TextView) findViewById(R.id.tvGroupFormTitle))
                    .setText(R.string.group_edit_title);
            loadGroupToEdit();
        }

        btnSaveGroup.setOnClickListener(v -> {
            // Detenemos la acción si algún campo no es válido.
            if (!validateGroupForm()) {
                return;
            }

            // Leemos el nombre sin espacios exteriores.
            String name = etGroupName.getText().toString().trim();

// Restamos uno porque la posición 0 es «Seleccionar tipo».
// validateGroupForm() ya ha rechazado esa posición.
            int typePosition = spGroupType.getSelectedItemPosition();
            String type = GROUP_TYPE_CODES[typePosition - 1];

            saveGroup(name, GroupType.valueOf(type));
        });
        imgGroupPhoto = findViewById(R.id.imgGroupPhoto);
        groupPhotoPlaceholder = findViewById(R.id.tvGroupPhoto);

        View groupPhotoContainer = findViewById(R.id.groupPhotoContainer);

        groupPhotoContainer.setOnClickListener(v -> showImageSourceDialog());

        // Recuperamos la foto pendiente y la imagen seleccionada al recrear la pantalla.
        if (savedInstanceState != null) {
            String savedCameraUri =
                    savedInstanceState.getString(STATE_CAMERA_PHOTO_URI);

            if (savedCameraUri != null) {
                cameraPhotoUri = Uri.parse(savedCameraUri);
            }

            String savedImageUri =
                    savedInstanceState.getString(STATE_GROUP_IMAGE_URI);

            if (savedImageUri != null) {
                showGroupImage(Uri.parse(savedImageUri));
            }
        }

    }
    /** Rellena el formulario con el grupo que se va a editar (sale de SQLite). */
    private void loadGroupToEdit() {
        GroupRepository.getInstance(this).getDetail(groupId,
                new RepositoryCallback<GroupDetail>() {
                    @Override
                    public void onSuccess(GroupDetail detail) {
                        if (isFinishing() || isDestroyed() || detail == null) {
                            return;
                        }
                        Group group = detail.getGroup();
                        etGroupName.setText(group.getName());
                        for (int i = 0; i < GROUP_TYPE_CODES.length; i++) {
                            if (GROUP_TYPE_CODES[i].equals(group.getType().name())) {
                                spGroupType.setSelection(i + 1);
                            }
                        }
                        currentImageUrl = group.getImageUrl();
                        if (currentImageUrl != null && selectedGroupImageUri == null) {
                            imgGroupPhoto.setVisibility(View.VISIBLE);
                            groupPhotoPlaceholder.setVisibility(View.GONE);
                            ImageLoader.get(GroupFormActivity.this)
                                    .load(currentImageUrl, imgGroupPhoto, R.drawable.ic_group);
                        }
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
    }

    /**
     * Guarda el grupo en el servidor. Si se ha elegido una imagen nueva, primero se sube
     * (POST /api/images) y su ruta se envía con el grupo. Necesita conexión.
     */
    private void saveGroup(String name, GroupType type) {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_LONG).show();
            return;
        }
        btnSaveGroup.setEnabled(false);
        if (selectedGroupImageUri != null) {
            ImageRepository.getInstance(this).upload(selectedGroupImageUri,
                    new RepositoryCallback<String>() {
                        @Override
                        public void onSuccess(String url) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            sendGroup(new GroupRequest(name, type, url));
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            btnSaveGroup.setEnabled(true);
                            Toast.makeText(GroupFormActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
        } else {
            sendGroup(new GroupRequest(name, type, currentImageUrl));
        }
    }

    private void sendGroup(GroupRequest request) {
        GroupRepository.getInstance(this).saveGroup(groupId, request,
                new RepositoryCallback<Group>() {
                    @Override
                    public void onSuccess(Group group) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(GroupFormActivity.this, R.string.group_saved,
                                Toast.LENGTH_SHORT).show();
                        if (groupId == 0) {
                            // Grupo nuevo: abrimos su detalle (ahí está el código para invitar).
                            Intent intent = new Intent(GroupFormActivity.this, GroupDetailActivity.class);
                            intent.putExtra(GroupDetailActivity.EXTRA_GROUP_ID, group.getId());
                            startActivity(intent);
                        }
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        btnSaveGroup.setEnabled(true);
                        Toast.makeText(GroupFormActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Comprueba el nombre y exige elegir un tipo de grupo.
     * Se eliminan los espacios exteriores antes de comprobar la longitud.
     *
     * @return true si el nombre y el tipo son válidos
     */
    private boolean validateGroupForm() {
        etGroupName.setError(null);

        String name = etGroupName.getText().toString().trim();

        if (name.length() < 2 || name.length() > 40) {
            etGroupName.setError(getString(R.string.group_name_invalid));
            etGroupName.requestFocus();
            return false;
        }

        // La primera opción es el marcador «Seleccionar tipo».
        if (spGroupType.getSelectedItemPosition() <= 0) {
            Toast.makeText(
                    this,
                    R.string.group_type_required,
                    Toast.LENGTH_SHORT
            ).show();

            spGroupType.requestFocus();
            return false;
        }

        return true;
    }
    /**
     * Carga una previsualización reducida en segundo plano.
     * Actualiza las vistas en el hilo principal y evita mostrar resultados antiguos.
     *
     * @param uri imagen elegida mediante el selector del sistema
     */
    private void showGroupImage(Uri uri) {
        Uri previousUri = selectedGroupImageUri;
        selectedGroupImageUri = uri;

        imageExecutor.execute(() -> {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(
                        getContentResolver(), uri);

                Bitmap bitmap = ImageDecoder.decodeBitmap(
                        source, (decoder, info, imageSource) -> {
                            int width = info.getSize().getWidth();
                            int height = info.getSize().getHeight();

                            // Limitamos el tamaño para no cargar la fotografía completa.
                            float scale = Math.min(
                                    1f, 1280f / Math.max(width, height));

                            decoder.setTargetSize(
                                    Math.max(1, Math.round(width * scale)),
                                    Math.max(1, Math.round(height * scale)));
                        });

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || !uri.equals(selectedGroupImageUri)) {
                        return;
                    }

                    imgGroupPhoto.setImageBitmap(bitmap);
                    imgGroupPhoto.setVisibility(View.VISIBLE);
                    groupPhotoPlaceholder.setVisibility(View.GONE);
                });

            } catch (IOException | SecurityException e) {
                Log.e(TAG, "No se pudo cargar la imagen del grupo", e);

                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || !uri.equals(selectedGroupImageUri)) {
                        return;
                    }

                    selectedGroupImageUri = previousUri;

                    Toast.makeText(
                            this,
                            R.string.group_photo_load_error,
                            Toast.LENGTH_SHORT
                    ).show();
                });
            }
        });
    }
    /**
     * Conserva la dirección de la imagen para recuperarla al recrear la pantalla.
     *
     * @param outState estado que Android guardará
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        if (selectedGroupImageUri != null) {
            outState.putString(
                    STATE_GROUP_IMAGE_URI,
                    selectedGroupImageUri.toString());
        }
        // Conservamos el destino para recuperar el resultado al volver de la cámara.
        if (cameraPhotoUri != null) {
            outState.putString(
                    STATE_CAMERA_PHOTO_URI,
                    cameraPhotoUri.toString());
        }
        super.onSaveInstanceState(outState);
    }

    /**
     * Cierra el ejecutor para que deje de aceptar trabajos al destruir la pantalla.
     */
    @Override
    protected void onDestroy() {
        imageExecutor.shutdown();
        super.onDestroy();
    }
    /**
     * Permite elegir la procedencia de la imagen del grupo.
     */
    private void showImageSourceDialog() {
        String[] options = {
                getString(R.string.group_photo_gallery),
                getString(R.string.group_photo_camera)
        };

        new AlertDialog.Builder(this)
                .setTitle(R.string.group_select_photo)
                .setItems(options, (dialog, position) -> {
                    if (position == 0) {
                        pickImageLauncher.launch(
                                new PickVisualMediaRequest.Builder()
                                        .setMediaType(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                        .build());
                    } else {
                        requestCameraPhoto();
                    }
                })
                .show();
    }

    /**
     * Comprueba el permiso antes de abrir la cámara.
     * Si ya se denegó, explica para qué se necesita antes de solicitarlo otra vez.
     */
    private void requestCameraPhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchGroupCamera();

        } else if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            new AlertDialog.Builder(this)
                    .setMessage(R.string.group_camera_rationale)
                    .setPositiveButton(android.R.string.ok, (dialog, which) ->
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();

        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    /**
     * Prepara un archivo temporal y abre la cámara del sistema.
     * FileProvider permite que la cámara escriba en ese archivo privado.
     */
    private void launchGroupCamera() {
        try {
            File directory = new File(getCacheDir(), "camera");

            if (!directory.exists() && !directory.mkdirs()) {
                throw new IOException("No se pudo crear la carpeta de la cámara.");
            }

            File photoFile = File.createTempFile("group_", ".jpg", directory);

            cameraPhotoUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    photoFile);

            takePictureLauncher.launch(cameraPhotoUri);

        } catch (IOException | ActivityNotFoundException | SecurityException e) {
            cameraPhotoUri = null;
            Log.e(TAG, "No se pudo abrir la cámara del grupo", e);

            Toast.makeText(
                    this,
                    R.string.group_camera_error,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }
}