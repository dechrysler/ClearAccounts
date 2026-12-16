package es.upm.clearaccounts;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import android.content.Intent;
import com.google.android.material.button.MaterialButton;
import android.util.Patterns;
import android.widget.EditText;
import android.widget.Toast;

import es.upm.clearaccounts.data.remote.dto.AuthResponse;
import es.upm.clearaccounts.data.repository.AuthRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;
import android.Manifest;
import android.widget.CheckBox;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public class LoginActivity extends AppCompatActivity {
    // Registramos el resultado del permiso antes de que la Activity se inicie.
    private final ActivityResultLauncher<String> localNetworkPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    granted -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }

                        if (granted) {
                            // Repetimos el clic para validar y continuar con el login.
                            findViewById(R.id.btnLogin).performClick();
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

        // Login persistente: si hay una sesión guardada (casilla «Mantener sesión
        // iniciada»), saltamos el formulario. Funciona también sin conexión, porque el
        // token se lee cifrado del propio móvil y los datos salen de SQLite.
        if (SessionManager.getInstance().isLoggedIn()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_login);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        //Primero localizamos el boton
        MaterialButton btnRegister = findViewById(R.id.btnRegister);
        //Anadimos un listener para cuando se hace cick
        btnRegister.setOnClickListener(v -> {
            //Indicamos que queremos abrir otro activity
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });

        EditText etEmail = findViewById(R.id.etEmail);
        EditText etPassword = findViewById(R.id.etPassword);
        CheckBox cbRememberSession = findViewById(R.id.cbRememberSession);
        MaterialButton btnLogin = findViewById(R.id.btnLogin);

        btnLogin.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();

            // Los espacios pueden formar parte de la contraseña.
            String password = etPassword.getText().toString();

            etEmail.setError(null);
            etPassword.setError(null);

            if (email.length() > 120
                    || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.setError(getString(R.string.login_email_invalid));
                etEmail.requestFocus();
                return;
            }

            if (password.trim().isEmpty() || password.length() > 72) {
                etPassword.setError(getString(R.string.login_password_invalid));
                etPassword.requestFocus();
                return;
            }
            // En Android 17+ hace falta permiso para hablar con el backend de la red local
            // (emulador 10.0.2.2 o la IP del PC en la wifi): lo pedimos antes de enviar.
            if (NetworkUtils.needsLocalNetworkPermission(this)) {

                localNetworkPermissionLauncher.launch(
                        Manifest.permission.ACCESS_LOCAL_NETWORK);

                // La petición continuará cuando se conceda el permiso.
                return;
            }
            // Evitamos repetir el login o abrir el registro mientras esperamos.
            btnLogin.setEnabled(false);
            btnRegister.setEnabled(false);

            AuthRepository.getInstance(LoginActivity.this).login(
                    email,
                    password,
                    new RepositoryCallback<AuthResponse>() {

                        /** Guarda la sesión (y la recuerda si se marcó la casilla) y abre la pantalla principal. */
                        @Override
                        public void onSuccess(AuthResponse auth) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }

                            // AuthInterceptor utilizará este token en futuras peticiones.
                            SessionManager.getInstance().startSession(
                                    auth.getToken(),
                                    auth.getUser().getId(),
                                    cbRememberSession.isChecked());

                            Intent intent = new Intent(
                                    LoginActivity.this,
                                    MainActivity.class);

                            startActivity(intent);

                            // Retiramos el login de la pila de Activities.
                            finish();
                        }

                        /** Muestra el error y permite corregir las credenciales. */
                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }

                            btnLogin.setEnabled(true);
                            btnRegister.setEnabled(true);

                            Toast.makeText(
                                    LoginActivity.this,
                                    message,
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
        });
    }
}