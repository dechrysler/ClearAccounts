package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.imageview.ShapeableImageView;

import java.io.File;
import java.io.IOException;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Expense;
import es.upm.clearaccounts.data.repository.AppExecutors;
import es.upm.clearaccounts.data.repository.ExpenseDetail;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.util.Labels;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.ShareUtils;

/**
 * Detalle de un gasto (F05): pantalla secundaria con la información completa de un elemento
 * de la lista (requisito mínimo 3).
 *
 * Acciones:
 * - Compartir texto (requisito mínimo 5) con un Intent ACTION_SEND.
 * - Compartir la foto del ticket (opcional «compartir multimedia») con FileProvider.
 * - Editar y borrar, solo si lo creé yo y hay conexión.
 *
 * Los datos salen de SQLite, así que el detalle también se ve sin conexión.
 */
public class ExpenseDetailActivity extends AppCompatActivity {

    /** Extra del Intent con el id del gasto a mostrar. */
    public static final String EXTRA_EXPENSE_ID = "es.upm.clearaccounts.EXTRA_EXPENSE_ID";
    private static final String TAG = "ExpenseDetailActivity";

    private long expenseId;
    private ExpenseDetail detail;

    private ShapeableImageView imgDetail;
    private TextView tvConcept;
    private TextView tvAmount;
    private TextView tvDescription;
    private TextView tvSplitsTitle;
    private LinearLayout layoutInfo;
    private LinearLayout layoutSplits;
    private LinearLayout layoutOwnerActions;
    private MaterialButton btnSharePhoto;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_expense_detail);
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

        expenseId = getIntent().getLongExtra(EXTRA_EXPENSE_ID, -1L);
        if (expenseId <= 0) {
            // Se abrió sin id (no debería pasar): no hay nada que mostrar.
            finish();
            return;
        }

        imgDetail = findViewById(R.id.imgDetail);
        tvConcept = findViewById(R.id.tvDetailConcept);
        tvAmount = findViewById(R.id.tvDetailAmount);
        tvDescription = findViewById(R.id.tvDetailDescription);
        tvSplitsTitle = findViewById(R.id.tvDetailSplitsTitle);
        layoutInfo = findViewById(R.id.layoutDetailInfo);
        layoutSplits = findViewById(R.id.layoutDetailSplits);
        layoutOwnerActions = findViewById(R.id.layoutDetailOwnerActions);
        btnSharePhoto = findViewById(R.id.btnDetailSharePhoto);

        MaterialButton btnShare = findViewById(R.id.btnDetailShare);
        btnShare.setOnClickListener(v -> {
            if (detail != null) {
                ShareUtils.shareText(this, buildShareText());
            }
        });
        btnSharePhoto.setOnClickListener(v -> shareReceiptPhoto());
        findViewById(R.id.btnDetailEdit).setOnClickListener(v -> openEdit());
        findViewById(R.id.btnDetailDelete).setOnClickListener(v -> confirmDelete());
    }

    /** Se recarga al volver, por si se acaba de editar el gasto. */
    @Override
    protected void onResume() {
        super.onResume();
        loadDetail();
    }

    private void loadDetail() {
        ExpenseRepository.getInstance(this).getDetail(expenseId,
                new RepositoryCallback<ExpenseDetail>() {
                    @Override
                    public void onSuccess(ExpenseDetail result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        if (result == null) {
                            // Lo ha borrado alguien (o yo) y ya no está en SQLite.
                            Toast.makeText(ExpenseDetailActivity.this,
                                    R.string.detail_not_found, Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }
                        detail = result;
                        showDetail();
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
    }

    /** Pinta todos los datos del gasto. */
    private void showDetail() {
        Expense expense = detail.getExpense();
        boolean hasReceipt = expense.getReceiptUrl() != null;
        // Foto del ticket a tamaño grande; si no hay, el icono de la categoría.
        imgDetail.setScaleType(hasReceipt
                ? android.widget.ImageView.ScaleType.CENTER_CROP
                : android.widget.ImageView.ScaleType.CENTER_INSIDE);
        ImageLoader.get(this).load(hasReceipt ? expense.getReceiptUrl() : detail.getCategoryIconUrl(),
                imgDetail, R.drawable.ic_receipt);

        tvConcept.setText(expense.getConcept());
        tvAmount.setText(Money.format(expense.getAmountCents()));

        layoutInfo.removeAllViews();
        addInfoRow(R.string.detail_category, detail.getCategoryName());
        addInfoRow(R.string.detail_date, DateUtils.formatShort(expense.getDate()));
        addInfoRow(R.string.detail_payment, Labels.paymentMethod(this, expense.getPaymentMethod()));
        addInfoRow(R.string.detail_type, getString(expense.isShared()
                ? R.string.filter_shared : R.string.filter_personal));
        if (expense.isShared()) {
            addInfoRow(R.string.detail_group, detail.getGroupName());
            addInfoRow(R.string.detail_payer, detail.getPayerName());
            addInfoRow(R.string.detail_split_type, Labels.splitType(this, expense.getSplitType()));
            addInfoRow(R.string.detail_my_share, Money.format(ExpenseRepository.myShareCents(
                    expense, es.upm.clearaccounts.session.SessionManager.getInstance().getUserId())));
        }
        addInfoRow(R.string.detail_created_by, detail.getCreatorName());

        String description = expense.getDescription();
        tvDescription.setVisibility(description == null || description.isEmpty()
                ? View.GONE : View.VISIBLE);
        tvDescription.setText(description);

        // Reparto: una fila por participante.
        layoutSplits.removeAllViews();
        boolean showSplits = expense.isShared() && !detail.getSplits().isEmpty();
        tvSplitsTitle.setVisibility(showSplits ? View.VISIBLE : View.GONE);
        for (ExpenseDetail.SplitLine line : detail.getSplits()) {
            String value = Money.format(line.getAmountCents());
            if (line.getPercentBp() != null) {
                value = getString(R.string.detail_split_percent, value,
                        Money.formatPercent(line.getPercentBp()));
            }
            addRow(layoutSplits, line.getName(), value);
        }

        btnSharePhoto.setVisibility(hasReceipt ? View.VISIBLE : View.GONE);
        // Editar y borrar: solo el creador (especificación 6.7).
        layoutOwnerActions.setVisibility(detail.isCreatedByMe() ? View.VISIBLE : View.GONE);
    }

    private void addInfoRow(int labelRes, String value) {
        addRow(layoutInfo, getString(labelRes), value);
    }

    /** Infla una fila «etiqueta · valor» y la añade al contenedor. */
    private void addRow(LinearLayout container, String label, String value) {
        View row = getLayoutInflater().inflate(R.layout.item_detail_row, container, false);
        ((TextView) row.findViewById(R.id.tvRowLabel)).setText(label);
        ((TextView) row.findViewById(R.id.tvRowValue)).setText(value);
        container.addView(row);
    }

    /** Texto que se comparte (especificación 6.10). */
    private String buildShareText() {
        Expense expense = detail.getExpense();
        String text = getString(R.string.share_expense_text, expense.getConcept(),
                Money.format(expense.getAmountCents()), DateUtils.formatShort(expense.getDate()),
                detail.getCategoryName());
        if (expense.isShared()) {
            text = getString(R.string.share_expense_text_shared, text, detail.getPayerName(),
                    detail.getGroupName());
        }
        return text;
    }

    /**
     * Comparte la foto del ticket. La imagen ya está en disco (la guardó el ImageLoader al
     * mostrarla o la sincronización), así que también funciona sin conexión.
     */
    private void shareReceiptPhoto() {
        if (detail == null || detail.getExpense().getReceiptUrl() == null) {
            return;
        }
        String text = buildShareText();
        File source = ImageLoader.get(this).fileFor(detail.getExpense().getReceiptUrl());
        // Copiar el archivo toca el disco: en segundo plano.
        AppExecutors.get().io().execute(() -> {
            try {
                if (!source.exists()) {
                    ImageLoader.get(this).prefetch(detail.getExpense().getReceiptUrl());
                }
                File shared = ShareUtils.copyToShared(this, source, "ticket_" + expenseId + ".jpg");
                AppExecutors.get().main(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        ShareUtils.shareImage(this, shared, text);
                    }
                });
            } catch (IOException e) {
                Log.e(TAG, "No se pudo preparar la imagen para compartir", e);
                AppExecutors.get().main(() -> Toast.makeText(this,
                        R.string.detail_share_photo_error, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void openEdit() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, ExpenseFormActivity.class);
        intent.putExtra(ExpenseFormActivity.EXTRA_EXPENSE_ID, expenseId);
        startActivity(intent);
    }

    /** Borrar pide confirmación porque no se puede deshacer. */
    private void confirmDelete() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.detail_delete_title)
                .setMessage(R.string.detail_delete_message)
                .setPositiveButton(R.string.detail_delete, (dialog, which) -> deleteExpense())
                .setNegativeButton(R.string.register_cancel, null)
                .show();
    }

    private void deleteExpense() {
        ExpenseRepository.getInstance(this).deleteExpense(expenseId,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(ExpenseDetailActivity.this, R.string.detail_deleted,
                                Toast.LENGTH_SHORT).show();
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(ExpenseDetailActivity.this, message,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }
}
