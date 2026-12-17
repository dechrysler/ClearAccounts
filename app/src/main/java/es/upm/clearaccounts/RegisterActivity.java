package es.upm.clearaccounts;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import android.widget.EditText;
import com.google.android.material.button.MaterialButton;
import android.util.Log;
import android.util.Patterns;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import android.widget.Toast;

import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.repository.AppExecutors;
import es.upm.clearaccounts.data.repository.AuthRepository;
import es.upm.clearaccounts.data.repository.ImageRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.data.repository.UserRepository;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.PhotoPicker;
import android.Manifest;
import android.content.Intent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;

/**
 * Formulario de registro (F02): nombre, correo, contraseña, repetir contraseña y, desde F27,
 * una foto de perfil opcional (cámara o galería).
 *
 * La foto no se puede subir aquí: {@code POST /api/images} exige el token de sesión, y en el
 * registro todavía no hay cuenta. Por eso se guarda solo la URI local y se sube al final,
 * cuando el código de 6 dígitos ya ha creado la cuenta y la sesión está iniciada.
 */
public class RegisterActivity extends AppCompatActivity {

    private static final String TAG = "RegisterActivity";
    /** Clave del estado donde se guarda la foto elegida para conservarla al girar la pantalla. */
    private static final String STATE_REGISTER_PHOTO_URI = "register_photo_uri";
    /** Lado mayor de la miniatura que se muestra en el círculo (80dp): más resolución sobra. */
    private static final int PHOTO_PREVIEW_MAX_SIDE = 320;

    // Registramos el resultado del permiso antes de que la Activity se inicie.
    private final ActivityResultLauncher<String> localNetworkPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    granted -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        if (granted) {
                            // Repetimos el clic para validar y continuar con el registro.
                            findViewById(R.id.btnRegisterSubmit).performClick();
                        } else {
                            Toast.makeText(
                                    this,
                                    R.string.local_network_permission_denied,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });

    // Campo: como los ActivityResultLauncher se registran antes de onCreate, el selector
    // de foto (cámara, galería y permiso CAMERA) también se crea aquí. Avisa con la URI
    // elegida a showSelectedPhoto().
    private final PhotoPicker photoPicker = new PhotoPicker(this, this::showSelectedPhoto);

    /** Foto elegida en el círculo (aún sin subir) o null si no se ha elegido ninguna. */
    @Nullable
    private Uri selectedPhotoUri;
    private ShapeableImageView imgRegisterPhoto;
    private TextView tvRegisterPhotoSymbol;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Si la cuenta ya se creó (p. ej. se giró la pantalla mientras subía la foto y el
        // diálogo del código se perdió al recrearse), no tiene sentido volver al formulario.
        if (SessionManager.getInstance().isLoggedIn()) {
            Intent intent = new Intent(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_register);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        MaterialButton btnRegisterCancel =
                findViewById(R.id.btnRegisterCancel);

        // F27: foto de perfil opcional. Recuperamos primero la foto de la cámara que
        // quedó pendiente y la foto ya elegida si Android ha recreado la pantalla.
        photoPicker.restoreState(savedInstanceState);
        imgRegisterPhoto = findViewById(R.id.imgRegisterPhoto);
        tvRegisterPhotoSymbol = findViewById(R.id.tvRegisterPhoto);
        findViewById(R.id.registerPhotoContainer)
                .setOnClickListener(v -> showPhotoSourceDialog());
        if (savedInstanceState != null) {
            String savedPhoto = savedInstanceState.getString(STATE_REGISTER_PHOTO_URI);
            if (savedPhoto != null) {
                // Se vuelve a decodificar la miniatura; la foto sigue sin subirse.
                showSelectedPhoto(Uri.parse(savedPhoto));
            }
        }

        // Cerramos el formulario y regresamos al LoginActivity que quedó detrás.
        btnRegisterCancel.setOnClickListener(v -> finish());
        // Localizamos los campos y el botón del formulario.
        EditText etRegisterName = findViewById(R.id.etRegisterName);
        EditText etRegisterEmail = findViewById(R.id.etRegisterEmail);
        EditText etRegisterPassword = findViewById(R.id.etRegisterPassword);
        EditText etRegisterConfirmPassword =
                findViewById(R.id.etRegisterConfirmPassword);

        MaterialButton btnRegisterSubmit =
                findViewById(R.id.btnRegisterSubmit);

        // Leemos los datos actuales cada vez que se pulsa «Registrarme».
        btnRegisterSubmit.setOnClickListener(v -> {
            String name = etRegisterName.getText().toString().trim();
            String email = etRegisterEmail.getText().toString().trim();

            // Conservamos los espacios de las contraseñas: pueden formar parte de ellas.
            String password = etRegisterPassword.getText().toString();
            String confirmPassword =
                    etRegisterConfirmPassword.getText().toString();

            // Limpiamos los errores de la comprobación anterior.
            etRegisterName.setError(null);
            etRegisterEmail.setError(null);
            etRegisterPassword.setError(null);
            etRegisterConfirmPassword.setError(null);

            // El nombre ya está limpio de espacios exteriores.
            if (name.length() < 2 || name.length() > 40) {
                etRegisterName.setError(getString(R.string.register_name_invalid));
                etRegisterName.requestFocus();
                return;
            }

            // Comprobamos el formato y la longitud admitida por el servidor.
            if (email.length() > 120
                    || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etRegisterEmail.setError(getString(R.string.register_email_invalid));
                etRegisterEmail.requestFocus();
                return;
            }

            // Comprobamos los espacios sin modificar la contraseña original.
            if (password.trim().isEmpty()
                    || password.length() < 8
                    || password.length() > 72) {
                etRegisterPassword.setError(getString(R.string.register_password_invalid));
                etRegisterPassword.requestFocus();
                return;
            }

            // BCrypt admite hasta 72 bytes: algunos caracteres ocupan varios bytes.
            if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
                etRegisterPassword.setError(getString(R.string.register_password_too_long));
                etRegisterPassword.requestFocus();
                return;
            }

            if (confirmPassword.isEmpty()) {
                etRegisterConfirmPassword.setError(
                        getString(R.string.register_confirm_required));
                etRegisterConfirmPassword.requestFocus();
                return;
            }

            // Los textos se comparan con equals(), que comprueba su contenido.
            if (!password.equals(confirmPassword)) {
                etRegisterConfirmPassword.setError(
                        getString(R.string.register_password_mismatch));
                etRegisterConfirmPassword.requestFocus();
                return;
            }
            // En Android 17+ hace falta permiso para hablar con el backend de la red local.
            if (NetworkUtils.needsLocalNetworkPermission(this)) {

                localNetworkPermissionLauncher.launch(
                        Manifest.permission.ACCESS_LOCAL_NETWORK);

                // La petición continuará cuando se conceda el permiso.
                return;
            }
            // Evitamos repetir la petición mientras esperamos la respuesta.
            btnRegisterSubmit.setEnabled(false);

            AuthRepository.getInstance(RegisterActivity.this).register(
                    name,
                    email,
                    password,
                    new RepositoryCallback<String>() {

                        /** Muestra la confirmación del envío del código. */
                        @Override
                        public void onSuccess(String message) {
                            // La respuesta puede llegar después de cerrar el formulario.
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }

                            btnRegisterSubmit.setEnabled(true);

                            Toast.makeText(
                                    RegisterActivity.this,
                                    message,
                                    Toast.LENGTH_LONG
                            ).show();

                            // Segundo paso: pedimos el código de 6 dígitos del correo.
                            showVerifyCodeDialog(email, password);
                        }

                        /** Permite corregir los datos o reintentar tras un error. */
                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }

                            btnRegisterSubmit.setEnabled(true);

                            Toast.makeText(
                                    RegisterActivity.this,
                                    message,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
        });
    }

    /**
     * Diálogo del código de activación. El backend crea la cuenta cuando recibe el código
     * de 6 dígitos enviado al correo junto con la misma contraseña del registro.
     *
     * Los botones «Verificar» y «Reenviar» se reasignan tras show() para que el diálogo NO
     * se cierre solo al pulsarlos (por defecto AlertDialog se cierra en cualquier botón);
     * así, si el código es incorrecto, el usuario puede corregirlo sin volver a empezar.
     */
    private void showVerifyCodeDialog(String email, String password) {
        View content = getLayoutInflater().inflate(R.layout.dialog_verify_code, null);
        TextView tvMessage = content.findViewById(R.id.tvVerifyMessage);
        EditText etCode = content.findViewById(R.id.etVerifyCode);
        tvMessage.setText(getString(R.string.verify_message, email));

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.verify_title)
                .setView(content)
                .setCancelable(false)
                .setPositiveButton(R.string.verify_button, null)
                .setNeutralButton(R.string.verify_resend, null)
                .setNegativeButton(R.string.register_cancel, null)
                .create();
        dialog.show();

        Button btnVerify = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button btnResend = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);

        btnVerify.setOnClickListener(v -> {
            String code = etCode.getText().toString().trim();
            if (!code.matches("\\d{6}")) {
                etCode.setError(getString(R.string.verify_code_invalid));
                return;
            }
            btnVerify.setEnabled(false);
            AuthRepository.getInstance(this).verifyRegistration(email, code, password,
                    new RepositoryCallback<AuthResponse>() {
                        @Override
                        public void onSuccess(AuthResponse auth) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            // Tras registrarse la sesión queda iniciada y recordada.
                            SessionManager.getInstance().startSession(
                                    auth.getToken(), auth.getUser().getId(), true);
                            if (selectedPhotoUri == null) {
                                // Sin foto elegida: entramos en la app directamente.
                                openMain(dialog);
                            } else {
                                // Con foto: ya hay token para subirla. El diálogo sigue
                                // abierto con «Verificar» desactivado mientras sube y se
                                // cierra al abrir MainActivity.
                                uploadProfilePhoto(dialog);
                            }
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            btnVerify.setEnabled(true);
                            etCode.setError(message);
                        }
                    });
        });

        btnResend.setOnClickListener(v -> {
            btnResend.setEnabled(false);
            AuthRepository.getInstance(this).resendCode(email,
                    new RepositoryCallback<String>() {
                        @Override
                        public void onSuccess(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            btnResend.setEnabled(true);
                            Toast.makeText(RegisterActivity.this, message,
                                    Toast.LENGTH_LONG).show();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            btnResend.setEnabled(true);
                            Toast.makeText(RegisterActivity.this, message,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
        });
    }

    /**
     * Abre el diálogo para elegir la foto de perfil: galería, cámara y, si ya hay una
     * foto elegida, quitarla. La galería usa el Photo Picker del sistema (no pide permisos);
     * la cámara pasa por {@link PhotoPicker}, que pide antes el permiso CAMERA.
     */
    private void showPhotoSourceDialog() {
        boolean hasPhoto = selectedPhotoUri != null;
        String[] options = hasPhoto
                ? new String[]{
                        getString(R.string.register_photo_gallery),
                        getString(R.string.register_photo_camera),
                        getString(R.string.register_photo_remove)}
                : new String[]{
                        getString(R.string.register_photo_gallery),
                        getString(R.string.register_photo_camera)};
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.register_photo_dialog_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        photoPicker.pickFromGallery();
                    } else if (which == 1) {
                        photoPicker.takePhoto(this);
                    } else {
                        clearSelectedPhoto();
                    }
                })
                .show();
    }

    /**
     * Muestra la foto elegida en el círculo, todavía sin subirla. La miniatura se decodifica
     * en segundo plano porque una foto de la cámara ocupa varios MB y decodificarla entera
     * en el hilo principal bloquearía la interfaz (y podría agotar la memoria).
     */
    private void showSelectedPhoto(Uri uri) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        Uri previousUri = selectedPhotoUri;
        selectedPhotoUri = uri;
        AppExecutors.get().io().execute(() -> {
            Bitmap preview = decodePreview(uri);
            AppExecutors.get().main(() -> {
                // La pantalla puede haberse cerrado o haberse elegido otra foto mientras tanto.
                if (isFinishing() || isDestroyed() || !uri.equals(selectedPhotoUri)) {
                    return;
                }
                if (preview == null) {
                    // No se puede leer: se conserva la foto que hubiera antes.
                    selectedPhotoUri = previousUri;
                    Toast.makeText(RegisterActivity.this, R.string.group_photo_load_error,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                imgRegisterPhoto.setImageBitmap(preview);
                imgRegisterPhoto.setVisibility(View.VISIBLE);
                // El «+» se oculta mientras haya una foto que se pueda quitar.
                tvRegisterPhotoSymbol.setVisibility(View.GONE);
            });
        });
    }

    /**
     * Decodifica una miniatura de la foto (lado mayor {@value #PHOTO_PREVIEW_MAX_SIDE} px) para
     * la vista previa del círculo. ImageDecoder respeta la orientación EXIF de la cámara.
     *
     * @return la miniatura o null si la URI no se puede leer
     */
    @Nullable
    private Bitmap decodePreview(Uri uri) {
        try {
            ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
            return ImageDecoder.decodeBitmap(source, (decoder, info, s) -> {
                int width = info.getSize().getWidth();
                int height = info.getSize().getHeight();
                float scale = Math.min(1f,
                        (float) PHOTO_PREVIEW_MAX_SIDE / Math.max(width, height));
                decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                        Math.max(1, Math.round(height * scale)));
            });
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "No se pudo leer la foto elegida", e);
            return null;
        }
    }

    /** Olvida la foto elegida y vuelve a mostrar el «+» en el círculo. */
    private void clearSelectedPhoto() {
        selectedPhotoUri = null;
        imgRegisterPhoto.setImageDrawable(null);
        imgRegisterPhoto.setVisibility(View.GONE);
        tvRegisterPhotoSymbol.setVisibility(View.VISIBLE);
    }

    /**
     * Sube la foto de perfil y la guarda en el usuario (F27). Es el último paso del registro,
     * cuando ya hay token: {@code POST /api/images} devuelve la ruta y {@code PUT /api/me} la
     * guarda junto al nombre del formulario. Si cualquier paso falla la cuenta ya existe:
     * se avisa y se entra igualmente en la app.
     */
    private void uploadProfilePhoto(AlertDialog verifyDialog) {
        Uri photoUri = selectedPhotoUri;
        if (photoUri == null) {
            openMain(verifyDialog);
            return;
        }
        Toast.makeText(this, R.string.register_photo_uploading, Toast.LENGTH_SHORT).show();
        ImageRepository.getInstance(this).upload(photoUri, new RepositoryCallback<String>() {
            @Override
            public void onSuccess(String url) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                // El nombre es el que se escribió en el formulario del registro.
                EditText etRegisterName = findViewById(R.id.etRegisterName);
                String name = etRegisterName.getText().toString().trim();
                UserRepository.getInstance(RegisterActivity.this).updateMe(name, url,
                        new RepositoryCallback<User>() {
                            @Override
                            public void onSuccess(User user) {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                openMain(verifyDialog);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                showPhotoUploadFailed(verifyDialog);
                            }
                        });
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                showPhotoUploadFailed(verifyDialog);
            }
        });
    }

    /**
     * La subida de la foto ha fallado, pero la cuenta ya está creada: se avisa de que se
     * puede poner desde Perfil y se entra en la app igualmente.
     */
    private void showPhotoUploadFailed(AlertDialog verifyDialog) {
        Toast.makeText(this, R.string.register_photo_failed, Toast.LENGTH_LONG).show();
        openMain(verifyDialog);
    }

    /**
     * Cierra el diálogo del código y abre MainActivity vaciando la pila de tareas: «atrás»
     * no vuelve al login ni al registro.
     */
    private void openMain(AlertDialog verifyDialog) {
        verifyDialog.dismiss();
        Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
        // FLAG_ACTIVITY_CLEAR_TASK borra las pantallas anteriores al arrancar la nueva.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /**
     * Conserva el estado del selector de foto (la foto de la cámara pendiente) y la foto
     * elegida para que girar la pantalla no la pierda.
     *
     * @param outState estado que Android guarda y devuelve en onCreate
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        photoPicker.saveState(outState);
        if (selectedPhotoUri != null) {
            outState.putString(STATE_REGISTER_PHOTO_URI, selectedPhotoUri.toString());
        }
    }
}