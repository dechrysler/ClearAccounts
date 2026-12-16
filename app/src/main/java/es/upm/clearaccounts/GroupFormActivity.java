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

public class GroupFormActivity extends AppCompatActivity {
    private EditText etGroupName;
    private Spinner spGroupType;
    // Códigos del contrato, en el mismo orden que los tipos del desplegable.
    private static final String[] GROUP_TYPE_CODES = {
            "TRIP", "COUPLE", "HOME", "FRIENDS", "OTHER"
    };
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

        MaterialButton btnSaveGroup = findViewById(R.id.btnSaveGroup);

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

// Aquí conectaremos posteriormente el guardado del grupo.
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
}