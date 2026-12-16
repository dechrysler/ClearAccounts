package es.upm.clearaccounts;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.journeyapps.barcodescanner.BarcodeEncoder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.adapter.ExpenseAdapter;
import es.upm.clearaccounts.adapter.GroupAdapter;
import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.util.InviteCodes;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.ShareUtils;

/**
 * Detalle de un grupo (F10): mi saldo, las deudas simplificadas (quién debe a quién), los
 * gastos del grupo y las acciones: añadir gasto, registrar un pago (F13), invitar con
 * código / QR / enlace (F07, F18, F19), compartir el resumen como texto y editar el grupo.
 *
 * Los saldos se calculan en el móvil con los datos de SQLite (BalanceCalculator), así que
 * se ven también sin conexión.
 */
public class GroupDetailActivity extends AppCompatActivity {

    /** Extra con el id del grupo a mostrar. */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";
    private static final String TAG = "GroupDetailActivity";
    private static final int QR_SIZE_PX = 600;

    private long groupId;
    private GroupDetail detail;

    private final List<ExpenseRow> expenseRows = new ArrayList<>();
    private ExpenseAdapter adapter;
    private View header;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_group_detail);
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

        groupId = getIntent().getLongExtra(EXTRA_GROUP_ID, -1L);
        if (groupId <= 0) {
            finish();
            return;
        }

        ListView listView = findViewById(R.id.listGroupExpenses);
        header = getLayoutInflater().inflate(R.layout.header_group_detail, listView, false);
        // La cabecera forma parte de la lista: así se desplaza junto con los gastos.
        listView.addHeaderView(header, null, false);
        adapter = new ExpenseAdapter(this, expenseRows);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (id > 0) {
                Intent intent = new Intent(this, ExpenseDetailActivity.class);
                intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, id);
                startActivity(intent);
            }
        });

        header.findViewById(R.id.btnGroupAddExpense).setOnClickListener(v -> {
            if (requireOnline()) {
                Intent intent = new Intent(this, ExpenseFormActivity.class);
                intent.putExtra(ExpenseFormActivity.EXTRA_GROUP_ID, groupId);
                startActivity(intent);
            }
        });
        header.findViewById(R.id.btnGroupSettle).setOnClickListener(v -> {
            if (requireOnline()) {
                showSettlementDialog(null);
            }
        });
        header.findViewById(R.id.btnGroupInvite).setOnClickListener(v -> showInviteDialog());
        header.findViewById(R.id.btnGroupShareSummary).setOnClickListener(v -> shareSummary());
        header.findViewById(R.id.btnGroupEdit).setOnClickListener(v -> {
            if (requireOnline()) {
                Intent intent = new Intent(this, GroupFormActivity.class);
                intent.putExtra(GroupFormActivity.EXTRA_GROUP_ID, groupId);
                startActivity(intent);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadDetail();
    }

    private void loadDetail() {
        GroupRepository.getInstance(this).getDetail(groupId, new RepositoryCallback<GroupDetail>() {
            @Override
            public void onSuccess(GroupDetail result) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (result == null) {
                    Toast.makeText(GroupDetailActivity.this, R.string.group_not_found,
                            Toast.LENGTH_SHORT).show();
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

    private void showDetail() {
        Group group = detail.getGroup();
        ImageLoader.get(this).load(group.getImageUrl(),
                header.findViewById(R.id.imgGroupDetail), R.drawable.ic_group);
        ((TextView) header.findViewById(R.id.tvGroupDetailName)).setText(group.getName());
        int members = detail.getMembers().size();
        ((TextView) header.findViewById(R.id.tvGroupDetailSummary)).setText(getString(
                R.string.group_summary,
                getResources().getQuantityString(R.plurals.group_members_count, members, members),
                Money.format(detail.getTotalCents())));
        GroupAdapter.bindBalance(this, header.findViewById(R.id.tvGroupDetailBalance),
                detail.getMyBalanceCents());

        // Deudas simplificadas. Pulsar una en la que participo abre el pago ya relleno.
        LinearLayout layoutDebts = header.findViewById(R.id.layoutDebts);
        layoutDebts.removeAllViews();
        long me = SessionManager.getInstance().getUserId();
        if (detail.getDebts().isEmpty()) {
            addDebtRow(layoutDebts, getString(R.string.group_debts_none), "", null);
        }
        for (GroupDetail.Debt debt : detail.getDebts()) {
            BalanceCalculator.Transfer transfer = debt.getTransfer();
            boolean mine = transfer.getFromUserId() == me || transfer.getToUserId() == me;
            addDebtRow(layoutDebts,
                    getString(R.string.group_debt_row, debt.getFromName(), debt.getToName()),
                    Money.format(transfer.getAmountCents()),
                    mine ? v -> {
                        if (requireOnline()) {
                            showSettlementDialog(transfer);
                        }
                    } : null);
        }

        header.findViewById(R.id.btnGroupEdit).setVisibility(
                detail.isCreatedByMe() ? View.VISIBLE : View.GONE);

        expenseRows.clear();
        expenseRows.addAll(detail.getExpenses());
        adapter.notifyDataSetChanged();
        header.findViewById(R.id.tvGroupExpensesEmpty).setVisibility(
                expenseRows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void addDebtRow(LinearLayout container, String label, String value,
            View.OnClickListener onClick) {
        View row = getLayoutInflater().inflate(R.layout.item_detail_row, container, false);
        ((TextView) row.findViewById(R.id.tvRowLabel)).setText(label);
        ((TextView) row.findViewById(R.id.tvRowValue)).setText(value);
        if (onClick != null) {
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setOnClickListener(onClick);
        }
        container.addView(row);
    }

    private boolean requireOnline() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    // ----------------------------------------------------------------- liquidaciones

    /**
     * Diálogo para registrar un pago entre dos miembros. Si viene de una deuda sugerida,
     * llega relleno con quién paga, quién recibe y el importe.
     */
    private void showSettlementDialog(BalanceCalculator.Transfer suggested) {
        if (detail == null) {
            return;
        }
        View content = getLayoutInflater().inflate(R.layout.dialog_settlement, null);
        Spinner spFrom = content.findViewById(R.id.spSettleFrom);
        Spinner spTo = content.findViewById(R.id.spSettleTo);
        EditText etAmount = content.findViewById(R.id.etSettleAmount);
        EditText etNote = content.findViewById(R.id.etSettleNote);

        List<GroupDetail.Member> members = detail.getMembers();
        ArrayAdapter<GroupDetail.Member> membersAdapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, members);
        membersAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFrom.setAdapter(membersAdapter);
        spTo.setAdapter(membersAdapter);

        long me = SessionManager.getInstance().getUserId();
        long from = suggested != null ? suggested.getFromUserId() : me;
        long to = suggested != null ? suggested.getToUserId() : -1;
        for (int i = 0; i < members.size(); i++) {
            if (members.get(i).getUserId() == from) {
                spFrom.setSelection(i);
            }
            if (members.get(i).getUserId() == to || (to == -1 && members.get(i).getUserId() != me)) {
                spTo.setSelection(i);
                if (to == -1) {
                    to = members.get(i).getUserId();
                }
            }
        }
        if (suggested != null) {
            etAmount.setText(Money.toEditable(suggested.getAmountCents()));
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.settle_title)
                .setView(content)
                .setPositiveButton(R.string.settle_button, null)
                .setNegativeButton(R.string.register_cancel, null)
                .create();
        dialog.show();
        Button btnSave = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        btnSave.setOnClickListener(v -> {
            GroupDetail.Member fromMember = (GroupDetail.Member) spFrom.getSelectedItem();
            GroupDetail.Member toMember = (GroupDetail.Member) spTo.getSelectedItem();
            long amount = Money.parseCentsOrInvalid(etAmount.getText().toString());
            if (amount <= 0) {
                etAmount.setError(getString(R.string.expense_amount_invalid));
                return;
            }
            if (fromMember.getUserId() == toMember.getUserId()) {
                Toast.makeText(this, R.string.settle_same_person, Toast.LENGTH_SHORT).show();
                return;
            }
            // Regla 6.6: la registra quien paga o quien cobra.
            if (fromMember.getUserId() != me && toMember.getUserId() != me) {
                Toast.makeText(this, R.string.settle_must_include_me, Toast.LENGTH_SHORT).show();
                return;
            }
            String note = etNote.getText().toString().trim();
            SettlementRequest request = new SettlementRequest(fromMember.getUserId(),
                    toMember.getUserId(), amount, DateUtils.toIso(Calendar.getInstance()),
                    note.isEmpty() ? null : note);
            btnSave.setEnabled(false);
            GroupRepository.getInstance(this).createSettlement(groupId, request,
                    new RepositoryCallback<Settlement>() {
                        @Override
                        public void onSuccess(Settlement result) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            dialog.dismiss();
                            Toast.makeText(GroupDetailActivity.this, R.string.settle_done,
                                    Toast.LENGTH_SHORT).show();
                            loadDetail();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            btnSave.setEnabled(true);
                            Toast.makeText(GroupDetailActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
        });
    }

    // ------------------------------------------------------------------- invitaciones

    /** Muestra el código, su QR (generado en el móvil con ZXing) y los botones para compartir. */
    private void showInviteDialog() {
        if (detail == null) {
            return;
        }
        Group group = detail.getGroup();
        String code = group.getInviteCode();
        View content = getLayoutInflater().inflate(R.layout.dialog_invite, null);
        ((TextView) content.findViewById(R.id.tvInviteCode)).setText(code);
        try {
            // El QR contiene el enlace, que termina en el código: sirve para las dos cosas.
            Bitmap qr = new BarcodeEncoder().encodeBitmap(InviteCodes.link(code),
                    BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX);
            ((ImageView) content.findViewById(R.id.imgInviteQr)).setImageBitmap(qr);
        } catch (WriterException e) {
            Log.e(TAG, "No se pudo generar el QR", e);
        }
        content.findViewById(R.id.btnInviteShareCode).setOnClickListener(v ->
                ShareUtils.shareText(this, getString(R.string.group_invite_text, group.getName(), code)));
        content.findViewById(R.id.btnInviteShareLink).setOnClickListener(v ->
                ShareUtils.shareText(this, getString(R.string.group_invite_text_link,
                        group.getName(), code, InviteCodes.link(code))));
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.group_invite_code, code))
                .setView(content)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    /** Comparte como texto el total del grupo y quién debe a quién (especificación 6.10). */
    private void shareSummary() {
        if (detail == null) {
            return;
        }
        StringBuilder text = new StringBuilder(getString(R.string.group_summary_share_header,
                detail.getGroup().getName(), Money.format(detail.getTotalCents())));
        if (detail.getDebts().isEmpty()) {
            text.append('\n').append(getString(R.string.group_summary_share_none));
        }
        for (GroupDetail.Debt debt : detail.getDebts()) {
            text.append('\n').append(getString(R.string.group_summary_share_debt, debt.getFromName(),
                    Money.format(debt.getTransfer().getAmountCents()), debt.getToName()));
        }
        ShareUtils.shareText(this, text.toString());
    }
}
