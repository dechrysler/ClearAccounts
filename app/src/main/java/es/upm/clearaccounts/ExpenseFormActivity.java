package es.upm.clearaccounts;

import es.upm.clearaccounts.domain.Money;
import androidx.appcompat.app.AppCompatActivity;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import android.app.DatePickerDialog;
import androidx.annotation.NonNull;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.imageview.ShapeableImageView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.model.ExpenseSplit;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.PaymentMethod;
import es.upm.clearaccounts.data.model.SplitType;
import es.upm.clearaccounts.data.remote.dto.ExpenseRequest;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.ImageRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.SplitCalculator;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.util.Labels;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.PhotoPicker;

/**
 * Formulario para crear o editar un gasto (F06), personal o compartido (F09), con foto del
 * ticket hecha con la cámara o elegida de la galería (F14).
 *
 * Opcional de la rúbrica «inserción y edición de datos»: el gasto se envía al servidor y,
 * si va bien, se guarda en SQLite. Guardar necesita conexión.
 *
 * En un gasto compartido el reparto se calcula en vivo con {@link SplitCalculator}
 * (partes iguales, importes exactos o porcentajes) y se muestra si cuadra al céntimo.
 */
public class ExpenseFormActivity extends AppCompatActivity {

    /** Extra: id del gasto a editar (si no viene, es un gasto nuevo). */
    public static final String EXTRA_EXPENSE_ID = "es.upm.clearaccounts.EXTRA_EXPENSE_ID";
    /** Extra: id del grupo para abrir directamente un gasto compartido de ese grupo. */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";

    //Conservar la fecha cuando android recrea la Activity
    private static final String STATE_EXPENSE_DATE = "expense_date";
    private static final String STATE_RECEIPT_URI = "receipt_local_uri";
    private static final String STATE_RECEIPT_URL = "receipt_url";

    // Inicialmente contiene la fecha de hoy.
    private final Calendar selectedDate = Calendar.getInstance();
    private MaterialButton btnExpenseDate;
    private EditText etExpenseAmount;
    private EditText etExpenseConcept;
    private Spinner spExpenseCategory;
    private EditText etExpenseDescription;
    private Spinner spExpensePaymentMethod;
    private MaterialButton btnSaveExpense;

    private MaterialButtonToggleGroup toggleExpenseType;
    private LinearLayout layoutShared;
    private Spinner spGroup;
    private Spinner spPayer;
    private MaterialButtonToggleGroup toggleSplitType;
    private LinearLayout layoutParticipants;
    private TextView tvSplitStatus;

    private ShapeableImageView imgReceipt;
    private MaterialButton btnReceiptRemove;

    /** 0 = gasto nuevo. */
    private long expenseId;
    /** Gasto que se está editando (null si es nuevo). */
    @Nullable
    private Expense editing;
    /** Grupo que hay que seleccionar cuando se carguen los grupos. */
    private long groupToSelect;

    private final List<Category> categories = new ArrayList<>();
    private final List<Group> groups = new ArrayList<>();
    private final List<GroupDetail.Member> members = new ArrayList<>();
    private final List<ParticipantRow> participantRows = new ArrayList<>();

    /** Foto ya subida al servidor (ruta relativa) o null. */
    @Nullable
    private String receiptUrl;
    /** Foto nueva todavía sin subir (cámara o galería) o null. */
    @Nullable
    private Uri receiptLocalUri;

    /** Partes del último cálculo válido; null si el reparto no cuadra. */
    @Nullable
    private List<ExpenseSplit> currentSplits;
    private String splitError;

    // Se crea como campo: registra sus ActivityResultLauncher antes de onCreate.
    private final PhotoPicker photoPicker = new PhotoPicker(this, this::showLocalReceipt);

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

        expenseId = getIntent().getLongExtra(EXTRA_EXPENSE_ID, 0L);
        groupToSelect = getIntent().getLongExtra(EXTRA_GROUP_ID, 0L);
        photoPicker.restoreState(savedInstanceState);

        // Recuperamos la fecha y la foto si Android ha recreado la pantalla.
        if (savedInstanceState != null) {
            if (savedInstanceState.containsKey(STATE_EXPENSE_DATE)) {
                selectedDate.setTimeInMillis(savedInstanceState.getLong(STATE_EXPENSE_DATE));
            }
            receiptUrl = savedInstanceState.getString(STATE_RECEIPT_URL);
            String local = savedInstanceState.getString(STATE_RECEIPT_URI);
            receiptLocalUri = local != null ? Uri.parse(local) : null;
        }

        findViews();
        setUpDate();
        setUpReceipt();
        setUpSharedSection();

        if (expenseId > 0) {
            ((TextView) findViewById(R.id.tvExpenseFormTitle)).setText(R.string.expense_edit_title);
        }
        if (groupToSelect > 0) {
            toggleExpenseType.check(R.id.btnTypeShared);
        }

        loadCategories();
        loadGroups();
        if (expenseId > 0) {
            loadExpenseToEdit();
        }
        btnSaveExpense.setOnClickListener(v -> save());
        updateReceiptPreview();
    }

    private void findViews() {
        btnExpenseDate = findViewById(R.id.btnExpenseDate);
        etExpenseAmount = findViewById(R.id.etExpenseAmount);
        etExpenseConcept = findViewById(R.id.etExpenseConcept);
        spExpenseCategory = findViewById(R.id.spExpenseCategory);
        etExpenseDescription = findViewById(R.id.etExpenseDescription);
        spExpensePaymentMethod = findViewById(R.id.spExpensePaymentMethod);
        btnSaveExpense = findViewById(R.id.btnSaveExpense);
        toggleExpenseType = findViewById(R.id.toggleExpenseType);
        layoutShared = findViewById(R.id.layoutShared);
        spGroup = findViewById(R.id.spExpenseGroup);
        spPayer = findViewById(R.id.spExpensePayer);
        toggleSplitType = findViewById(R.id.toggleSplitType);
        layoutParticipants = findViewById(R.id.layoutParticipants);
        tvSplitStatus = findViewById(R.id.tvSplitStatus);
        imgReceipt = findViewById(R.id.imgReceipt);
        btnReceiptRemove = findViewById(R.id.btnReceiptRemove);
    }

    // ----------------------------------------------------------------- fecha (chrysler)

    private void setUpDate() {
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
    }

    /**
     * Muestra la fecha seleccionada con formato español.
     */
    private void updateDateButton() {
        DateFormat formatter = DateFormat.getDateInstance(
                DateFormat.SHORT, Locale.forLanguageTag("es-ES"));

        btnExpenseDate.setText(formatter.format(selectedDate.getTime()));
    }

    // -------------------------------------------------------------------- foto del ticket

    private void setUpReceipt() {
        findViewById(R.id.btnReceiptCamera).setOnClickListener(v -> photoPicker.takePhoto(this));
        findViewById(R.id.btnReceiptGallery).setOnClickListener(v -> photoPicker.pickFromGallery());
        btnReceiptRemove.setOnClickListener(v -> {
            receiptUrl = null;
            receiptLocalUri = null;
            updateReceiptPreview();
        });
    }

    /** Llega de la cámara o de la galería: se sube al guardar. */
    private void showLocalReceipt(Uri uri) {
        receiptLocalUri = uri;
        updateReceiptPreview();
    }

    private void updateReceiptPreview() {
        if (receiptLocalUri != null) {
            imgReceipt.setVisibility(View.VISIBLE);
            imgReceipt.setTag(null);
            imgReceipt.setImageURI(receiptLocalUri);
        } else if (receiptUrl != null) {
            imgReceipt.setVisibility(View.VISIBLE);
            ImageLoader.get(this).load(receiptUrl, imgReceipt, R.drawable.ic_receipt);
        } else {
            imgReceipt.setVisibility(View.GONE);
        }
        btnReceiptRemove.setVisibility(
                receiptLocalUri != null || receiptUrl != null ? View.VISIBLE : View.GONE);
    }

    // ------------------------------------------------------------------ datos de SQLite

    private void loadCategories() {
        ExpenseRepository.getInstance(this).getCategories(new RepositoryCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> result) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                categories.clear();
                categories.addAll(result);
                List<String> labels = new ArrayList<>();
                labels.add(getString(R.string.expense_category_hint));
                for (Category category : categories) {
                    labels.add(category.getName());
                }
                spExpenseCategory.setAdapter(spinnerAdapter(labels));
                if (result.isEmpty()) {
                    Toast.makeText(ExpenseFormActivity.this, R.string.expense_no_categories,
                            Toast.LENGTH_LONG).show();
                }
                if (editing != null) {
                    selectCategory(editing.getCategoryId());
                }
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void selectCategory(long categoryId) {
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).getId() == categoryId) {
                spExpenseCategory.setSelection(i + 1); // +1 por «Seleccionar categoría»
                return;
            }
        }
    }

    private void loadExpenseToEdit() {
        ExpenseRepository.getInstance(this).getExpense(expenseId, new RepositoryCallback<Expense>() {
            @Override
            public void onSuccess(Expense expense) {
                if (isFinishing() || isDestroyed() || expense == null) {
                    return;
                }
                editing = expense;
                etExpenseAmount.setText(Money.toEditable(expense.getAmountCents()));
                etExpenseConcept.setText(expense.getConcept());
                etExpenseDescription.setText(expense.getDescription());
                selectedDate.setTimeInMillis(DateUtils.fromIso(expense.getDate()).getTimeInMillis());
                updateDateButton();
                for (int i = 0; i < Labels.PAYMENT_METHODS.length; i++) {
                    if (Labels.PAYMENT_METHODS[i] == expense.getPaymentMethod()) {
                        spExpensePaymentMethod.setSelection(i);
                    }
                }
                if (receiptUrl == null && receiptLocalUri == null) {
                    receiptUrl = expense.getReceiptUrl();
                    updateReceiptPreview();
                }
                selectCategory(expense.getCategoryId());
                // Al editar no se puede cambiar ni el tipo ni el grupo (especificación 4.7).
                toggleExpenseType.check(expense.isShared() ? R.id.btnTypeShared : R.id.btnTypePersonal);
                findViewById(R.id.btnTypePersonal).setEnabled(false);
                findViewById(R.id.btnTypeShared).setEnabled(false);
                if (expense.isShared()) {
                    groupToSelect = expense.getGroupId();
                    selectGroup(groupToSelect);
                    spGroup.setEnabled(false);
                }
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    // -------------------------------------------------------------- gasto compartido

    private void setUpSharedSection() {
        toggleExpenseType.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            boolean shared = checkedId == R.id.btnTypeShared;
            layoutShared.setVisibility(shared ? View.VISIBLE : View.GONE);
            if (shared && groups.isEmpty()) {
                Toast.makeText(this, R.string.expense_no_groups, Toast.LENGTH_LONG).show();
            }
        });
        toggleSplitType.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                updateParticipantInputs();
                recompute();
            }
        });
        spGroup.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < groups.size()) {
                    loadMembers(groups.get(position).getId());
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        etExpenseAmount.addTextChangedListener(new SimpleWatcher(this::recompute));
    }

    private void loadGroups() {
        GroupRepository.getInstance(this).getGroups(new RepositoryCallback<List<Group>>() {
            @Override
            public void onSuccess(List<Group> result) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                groups.clear();
                groups.addAll(result);
                List<String> labels = new ArrayList<>();
                for (Group group : groups) {
                    labels.add(group.getName());
                }
                spGroup.setAdapter(spinnerAdapter(labels));
                if (groupToSelect > 0) {
                    selectGroup(groupToSelect);
                }
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void selectGroup(long groupId) {
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).getId() == groupId) {
                spGroup.setSelection(i);
                loadMembers(groupId);
                return;
            }
        }
    }

    /** Carga los miembros del grupo: pagador y una fila por participante. */
    private void loadMembers(long groupId) {
        GroupRepository.getInstance(this).getMembers(groupId,
                new RepositoryCallback<List<GroupDetail.Member>>() {
                    @Override
                    public void onSuccess(List<GroupDetail.Member> result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        members.clear();
                        members.addAll(result);
                        ArrayAdapter<GroupDetail.Member> payerAdapter = new ArrayAdapter<>(
                                ExpenseFormActivity.this, android.R.layout.simple_spinner_item, members);
                        payerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                        spPayer.setAdapter(payerAdapter);
                        // Por defecto pago yo (o, al editar, quien pagó).
                        long payer = editing != null && editing.isShared()
                                ? editing.getPayerId() : SessionManager.getInstance().getUserId();
                        for (int i = 0; i < members.size(); i++) {
                            if (members.get(i).getUserId() == payer) {
                                spPayer.setSelection(i);
                            }
                        }
                        buildParticipantRows();
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
    }

    /** Una fila por miembro; al editar, se marcan los participantes con sus valores. */
    private void buildParticipantRows() {
        layoutParticipants.removeAllViews();
        participantRows.clear();

        Map<Long, ExpenseSplit> editSplits = new HashMap<>();
        if (editing != null && editing.isShared() && editing.getSplits() != null) {
            for (ExpenseSplit split : editing.getSplits()) {
                editSplits.put(split.getUserId(), split);
            }
            if (editing.getSplitType() == SplitType.EXACT) {
                toggleSplitType.check(R.id.btnSplitExact);
            } else if (editing.getSplitType() == SplitType.PERCENT) {
                toggleSplitType.check(R.id.btnSplitPercent);
            }
        }

        for (GroupDetail.Member member : members) {
            View view = getLayoutInflater().inflate(R.layout.item_split_participant,
                    layoutParticipants, false);
            ParticipantRow row = new ParticipantRow(member, view);
            row.checkBox.setText(member.getName());
            ExpenseSplit split = editSplits.get(member.getUserId());
            if (!editSplits.isEmpty()) {
                row.checkBox.setChecked(split != null);
                if (split != null && editing.getSplitType() == SplitType.EXACT) {
                    row.value.setText(Money.toEditable(split.getAmountCents()));
                } else if (split != null && split.getPercentBp() != null) {
                    row.value.setText(Money.toEditable(split.getPercentBp()));
                }
            }
            row.checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                row.value.setEnabled(isChecked);
                recompute();
            });
            row.value.addTextChangedListener(new SimpleWatcher(this::recompute));
            participantRows.add(row);
            layoutParticipants.addView(view);
        }
        updateParticipantInputs();
        recompute();
    }

    /** Muestra el campo de valor solo en «exactos» (€) o «porcentajes» (%). */
    private void updateParticipantInputs() {
        SplitType type = selectedSplitType();
        for (ParticipantRow row : participantRows) {
            row.value.setVisibility(type == SplitType.EQUAL ? View.GONE : View.VISIBLE);
            row.value.setHint(type == SplitType.PERCENT ? "%" : "€");
            row.value.setEnabled(row.checkBox.isChecked());
        }
    }

    private SplitType selectedSplitType() {
        int checked = toggleSplitType.getCheckedButtonId();
        if (checked == R.id.btnSplitExact) {
            return SplitType.EXACT;
        }
        if (checked == R.id.btnSplitPercent) {
            return SplitType.PERCENT;
        }
        return SplitType.EQUAL;
    }

    /**
     * Recalcula el reparto con cada cambio y enseña la parte de cada uno y si cuadra.
     * Deja en {@link #currentSplits} el reparto válido, o null y el motivo en splitError.
     */
    private void recompute() {
        currentSplits = null;
        if (participantRows.isEmpty()) {
            return;
        }
        long total = Money.parseCentsOrInvalid(etExpenseAmount.getText().toString());
        List<ParticipantRow> selected = new ArrayList<>();
        for (ParticipantRow row : participantRows) {
            row.result.setText(R.string.split_none);
            if (row.checkBox.isChecked()) {
                selected.add(row);
            }
        }
        if (total <= 0) {
            showSplitStatus(getString(R.string.split_need_amount), false);
            return;
        }
        if (selected.isEmpty()) {
            showSplitStatus(getString(R.string.split_need_participant), false);
            return;
        }

        List<Long> ids = new ArrayList<>();
        for (ParticipantRow row : selected) {
            ids.add(row.member.getUserId());
        }
        List<SplitCalculator.Share> shares;
        SplitType type = selectedSplitType();
        if (type == SplitType.EQUAL) {
            shares = SplitCalculator.equal(total, ids);
        } else if (type == SplitType.EXACT) {
            List<Long> amounts = new ArrayList<>();
            shares = new ArrayList<>();
            for (ParticipantRow row : selected) {
                long amount = Money.parseCentsOrInvalid(row.value.getText().toString());
                if (amount < 0) {
                    showSplitStatus(getString(R.string.split_invalid_value), false);
                    return;
                }
                amounts.add(amount);
                shares.add(new SplitCalculator.Share(row.member.getUserId(), amount, null));
            }
            long diff = SplitCalculator.exactDifference(total, amounts);
            if (diff != 0) {
                showSplitStatus(getString(diff > 0 ? R.string.split_missing : R.string.split_extra,
                        Money.format(Math.abs(diff))), false);
                showShares(shares);
                return;
            }
        } else {
            List<Integer> percents = new ArrayList<>();
            int sum = 0;
            for (ParticipantRow row : selected) {
                int bp = Money.parsePercentBp(row.value.getText().toString());
                if (bp < 0) {
                    showSplitStatus(getString(R.string.split_invalid_value), false);
                    return;
                }
                percents.add(bp);
                sum += bp;
            }
            if (sum != 10000) {
                showSplitStatus(getString(R.string.split_percent_sum, Money.formatPercent(sum)), false);
                return;
            }
            shares = SplitCalculator.percent(total, ids, percents);
        }

        showShares(shares);
        List<ExpenseSplit> splits = new ArrayList<>();
        for (SplitCalculator.Share share : shares) {
            splits.add(new ExpenseSplit(share.getUserId(), share.getAmountCents(), share.getPercentBp()));
        }
        currentSplits = splits;
        showSplitStatus(getString(R.string.split_ok), true);
    }

    private void showShares(List<SplitCalculator.Share> shares) {
        for (SplitCalculator.Share share : shares) {
            for (ParticipantRow row : participantRows) {
                if (row.member.getUserId() == share.getUserId()) {
                    row.result.setText(Money.format(share.getAmountCents()));
                }
            }
        }
    }

    private void showSplitStatus(String text, boolean ok) {
        splitError = ok ? null : text;
        tvSplitStatus.setText(text);
        tvSplitStatus.setTextColor(ContextCompat.getColor(this,
                ok ? R.color.login_primary : R.color.danger));
    }

    // ---------------------------------------------------------------------- guardar

    private boolean isShared() {
        return toggleExpenseType.getCheckedButtonId() == R.id.btnTypeShared;
    }

    private void save() {
        if (!validateRequiredFields()) {
            return;
        }
        long amountCents;
        try {
            // Valida el formato, comprueba los límites y convierte a céntimos.
            amountCents = Money.parseExpenseAmount(etExpenseAmount.getText().toString());
        } catch (IllegalArgumentException e) {
            // Mostramos un mensaje de recursos, no el mensaje técnico de la excepción.
            etExpenseAmount.setError(getString(R.string.expense_amount_invalid));
            etExpenseAmount.requestFocus();
            return;
        }
        if (isShared()) {
            if (groups.isEmpty() || spGroup.getSelectedItemPosition() < 0) {
                Toast.makeText(this, R.string.expense_no_groups, Toast.LENGTH_LONG).show();
                return;
            }
            recompute();
            if (currentSplits == null) {
                Toast.makeText(this, splitError, Toast.LENGTH_LONG).show();
                return;
            }
        }
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_LONG).show();
            return;
        }

        btnSaveExpense.setEnabled(false);
        if (receiptLocalUri != null) {
            // Primero se sube la foto; con la ruta que devuelve el servidor se guarda el gasto.
            ImageRepository.getInstance(this).upload(receiptLocalUri, new RepositoryCallback<String>() {
                @Override
                public void onSuccess(String url) {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    receiptUrl = url;
                    receiptLocalUri = null;
                    sendExpense(amountCents);
                }

                @Override
                public void onError(String message) {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    btnSaveExpense.setEnabled(true);
                    Toast.makeText(ExpenseFormActivity.this, message, Toast.LENGTH_LONG).show();
                }
            });
        } else {
            sendExpense(amountCents);
        }
    }

    private void sendExpense(long amountCents) {
        String concept = etExpenseConcept.getText().toString().trim();
        String description = etExpenseDescription.getText().toString().trim();
        // El contrato permite null cuando no hay descripción.
        if (description.isEmpty()) {
            description = null;
        }
        PaymentMethod paymentMethod =
                Labels.PAYMENT_METHODS[spExpensePaymentMethod.getSelectedItemPosition()];
        long categoryId = categories.get(spExpenseCategory.getSelectedItemPosition() - 1).getId();

        ExpenseRequest request;
        if (isShared()) {
            Group group = groups.get(spGroup.getSelectedItemPosition());
            GroupDetail.Member payer = (GroupDetail.Member) spPayer.getSelectedItem();
            request = new ExpenseRequest(group.getId(), payer.getUserId(), categoryId, concept,
                    description, amountCents, DateUtils.toIso(selectedDate), paymentMethod,
                    receiptUrl, selectedSplitType(), currentSplits);
        } else {
            // Personal: sin grupo ni reparto; el servidor pone como pagador al usuario del token.
            request = new ExpenseRequest(null, null, categoryId, concept, description,
                    amountCents, DateUtils.toIso(selectedDate), paymentMethod, receiptUrl,
                    null, null);
        }

        ExpenseRepository.getInstance(this).saveExpense(expenseId, request,
                new RepositoryCallback<Expense>() {
                    @Override
                    public void onSuccess(Expense result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(ExpenseFormActivity.this, R.string.expense_saved,
                                Toast.LENGTH_SHORT).show();
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        btnSaveExpense.setEnabled(true);
                        Toast.makeText(ExpenseFormActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Comprueba que los campos obligatorios estén cumplimentados.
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
     * Conserva la fecha y la foto para restaurarlas al recrear la Activity,
     * por ejemplo cuando el usuario gira el móvil o vuelve de la cámara.
     *
     * @param outState estado que Android guardará
     */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putLong(
                STATE_EXPENSE_DATE, selectedDate.getTimeInMillis());
        outState.putString(STATE_RECEIPT_URL, receiptUrl);
        if (receiptLocalUri != null) {
            outState.putString(STATE_RECEIPT_URI, receiptLocalUri.toString());
        }
        photoPicker.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    private ArrayAdapter<String> spinnerAdapter(List<String> items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    /** Vistas de la fila de un participante. */
    private static final class ParticipantRow {
        final GroupDetail.Member member;
        final CheckBox checkBox;
        final EditText value;
        final TextView result;

        ParticipantRow(GroupDetail.Member member, View view) {
            this.member = member;
            this.checkBox = view.findViewById(R.id.cbParticipant);
            this.value = view.findViewById(R.id.etShareValue);
            this.result = view.findViewById(R.id.tvShareResult);
        }
    }

    /** TextWatcher que solo avisa cuando el texto ya ha cambiado. */
    private static final class SimpleWatcher implements TextWatcher {
        private final Runnable onChange;

        SimpleWatcher(Runnable onChange) {
            this.onChange = onChange;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            onChange.run();
        }
    }
}
