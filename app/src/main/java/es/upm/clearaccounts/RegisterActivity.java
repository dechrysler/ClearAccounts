package es.upm.clearaccounts;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import android.widget.EditText;
import com.google.android.material.button.MaterialButton;
import android.util.Patterns;
import java.nio.charset.StandardCharsets;
import android.widget.Toast;

import es.upm.clearaccounts.data.repository.AuthRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

public class RegisterActivity extends AppCompatActivity {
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
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_register);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        MaterialButton btnRegisterCancel =
                findViewById(R.id.btnRegisterCancel);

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
            // Comprobamos si utilizamos el backend local.
            String apiHost = Uri.parse(BuildConfig.API_BASE_URL).getHost();

            boolean isLocalBackend =
                    "10.0.2.2".equals(apiHost)
                            || "localhost".equals(apiHost);

            // Solicitamos el permiso antes de enviar la petición en Android 17 o superior.
            if (isLocalBackend
                    && Build.VERSION.SDK_INT >= 37
                    && ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACCESS_LOCAL_NETWORK)
                    != PackageManager.PERMISSION_GRANTED) {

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

                            // Aquí abriremos después el diálogo para introducir el código.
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
}