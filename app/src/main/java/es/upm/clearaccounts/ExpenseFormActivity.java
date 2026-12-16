package es.upm.clearaccounts;

import es.upm.clearaccounts.domain.Money;
import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import android.app.DatePickerDialog;
import androidx.annotation.NonNull;
import com.google.android.material.button.MaterialButton;
import java.text.DateFormat;
import java.util.Calendar;
import java.time.LocalDate;
import java.util.Locale;

import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

public class ExpenseFormActivity extends AppCompatActivity {
    //Conservar la fecha cuando android recrea la Activity
    private static final String STATE_EXPENSE_DATE = "expense_date";
    // Inicialmente contiene la fecha de hoy.
    private final Calendar selectedDate = Calendar.getInstance();
    private MaterialButton btnExpenseDate;
    private EditText etExpenseAmount;
    private EditText etExpenseConcept;
    private Spinner spExpenseCategory;
    // Importe validado en céntimos, preparado para el futuro guardado.
    private long expenseAmountCents;
    private EditText etExpenseDescription;
    private Spinner spExpensePaymentMethod;

    // Mismo orden que las opciones de expense_payment_methods en strings.xml.
    private static final String[] PAYMENT_METHOD_CODES = {
            "CARD", "CASH", "BIZUM", "TRANSFER", "OTHER"
    };
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_expense_form);

        // Adaptamos los márgenes exteriores a las barras del sistema.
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
        // Recuperamos la fecha elegida si Android ha recreado la pantalla.
        if (savedInstanceState != null
                && savedInstanceState.containsKey(STATE_EXPENSE_DATE)) {
            selectedDate.setTimeInMillis(
                    savedInstanceState.getLong(STATE_EXPENSE_DATE));
        }
        btnExpenseDate = findViewById(R.id.btnExpenseDate);
        updateDateButton();

        btnExpenseDate.setOnClickListener(v -> {
            DatePickerDialog dialog = new DatePickerDialog(
                    ExpenseFormActivity.this,
                    (view, year, month, dayOfMonth) -> {
                        // Calendar y DatePicker utilizan meses de 0 a 11.
                        selectedDate.set(year, month, dayOfMonth);
                        updateDateButton();
                    },
                    selectedDate.get(Calendar.YEAR),
                    selectedDate.get(Calendar.MONTH),
                    selectedDate.get(Calendar.DAY_OF_MONTH));

            // La especificación no permite gastos con fecha futura.
            dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
            dialog.show();
        });
        //Localizamos los campos que vamos a comprobar
        etExpenseAmount = findViewById(R.id.etExpenseAmount);
        etExpenseConcept = findViewById(R.id.etExpenseConcept);
        spExpenseCategory = findViewById(R.id.spExpenseCategory);
        etExpenseDescription = findViewById(R.id.etExpenseDescription);
        spExpensePaymentMethod = findViewById(R.id.spExpensePaymentMethod);
        MaterialButton btnSaveExpense = findViewById(R.id.btnSaveExpense);
        btnSaveExpense.setOnClickListener(v -> {
            if (!validateRequiredFields()) {
                return;
            }

            try {
                // Valida el formato, comprueba los límites y convierte a céntimos.
                expenseAmountCents = Money.parseExpenseAmount(
                        etExpenseAmount.getText().toString());

            } catch (IllegalArgumentException e) {
                // Mostramos un mensaje de recursos, no el mensaje técnico de la excepción.
                etExpenseAmount.setError(
                        getString(R.string.expense_amount_invalid));
                etExpenseAmount.requestFocus();
                return;
            }

            // Quitamos los espacios exteriores del concepto y la descripción.
            String concept = etExpenseConcept.getText().toString().trim();
            String description = etExpenseDescription.getText().toString().trim();

            // El contrato permite null cuando no hay descripción.
                        if (description.isEmpty()) {
                            description = null;
                        }

            // Convertimos la opción visible al código técnico correspondiente.
                        int paymentPosition = spExpensePaymentMethod.getSelectedItemPosition();
                        String paymentMethod = PAYMENT_METHOD_CODES[paymentPosition];

            // Preparamos la fecha como yyyy-MM-dd, el formato del contrato.
            // Calendar cuenta los meses desde 0; LocalDate los cuenta desde 1.
                        String date = LocalDate.of(
                                selectedDate.get(Calendar.YEAR),
                                selectedDate.get(Calendar.MONTH) + 1,
                                selectedDate.get(Calendar.DAY_OF_MONTH)
                        ).toString();

            // Aquí construiremos la petición cuando conectemos el guardado.
        });
    }
    /**
     * Comprueba que los campos obligatorios estén cumplimentados.
     * La comprobación del formato y del rango del importe se añadirá después.
     *
     * @return true si hay importe, concepto y una categoría seleccionada
     */
    private boolean validateRequiredFields() {
        // Limpiamos los errores de intentos anteriores.
        etExpenseAmount.setError(null);
        etExpenseConcept.setError(null);

        if (etExpenseAmount.getText().toString().trim().isEmpty()) {
            etExpenseAmount.setError(getString(R.string.expense_amount_required));
            etExpenseAmount.requestFocus();
            return false;
        }

        if (etExpenseConcept.getText().toString().trim().isEmpty()) {
            etExpenseConcept.setError(getString(R.string.expense_concept_required));
            etExpenseConcept.requestFocus();
            return false;
        }

        // La posición 0 es el marcador «Seleccionar categoría».
        if (spExpenseCategory.getSelectedItemPosition() <= 0) {
            Toast.makeText(
                    this,
                    R.string.expense_category_required,
                    Toast.LENGTH_SHORT
            ).show();

            spExpenseCategory.requestFocus();
            return false;
        }

        return true;
    }
    /**
     * Muestra la fecha seleccionada con formato español.
     */
    private void updateDateButton() {
        DateFormat formatter = DateFormat.getDateInstance(
                DateFormat.SHORT, Locale.forLanguageTag("es-ES"));

        btnExpenseDate.setText(formatter.format(selectedDate.getTime()));
    }

    /**
     * Conserva la fecha seleccionada para restaurarla al recrear la Activity,
     * por ejemplo cuando el usuario gira el móvil.
     *
     * @param outState estado que Android guardará
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putLong(
                STATE_EXPENSE_DATE, selectedDate.getTimeInMillis());
        super.onSaveInstanceState(outState);
    }
}
