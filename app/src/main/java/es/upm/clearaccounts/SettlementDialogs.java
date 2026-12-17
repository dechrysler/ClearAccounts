package es.upm.clearaccounts;

import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Diálogo «Registrar un pago» entre dos miembros de un grupo (F13, F24).
 *
 * Se sacó de {@link GroupDetailActivity} a un método estático para reutilizarlo también en
 * {@link PairHistoryActivity}. Aplica las reglas de la especificación 6.6: el importe es
 * mayor que 0, pagador y receptor son distintos y uno de los dos soy yo. El pago se envía al
 * servidor (necesita conexión) y, si va bien, se avisa con {@code onSaved}.
 */
public final class SettlementDialogs {

    private SettlementDialogs() {
    }

    /**
     * Muestra el diálogo para registrar un pago. Si llega un pago sugerido, los desplegables
     * y el importe vienen ya rellenos.
     *
     * @param activity Activity que muestra el diálogo (se usa como contexto)
     * @param groupId id del grupo
     * @param members miembros del grupo con sus nombres para los desplegables
     * @param suggested pago sugerido (quién paga, quién recibe e importe) o null
     * @param onSaved se ejecuta en el hilo principal cuando el pago se ha guardado
     */
    public static void show(AppCompatActivity activity, long groupId,
            List<GroupDetail.Member> members, @Nullable BalanceCalculator.Transfer suggested,
            Runnable onSaved) {
        View content = activity.getLayoutInflater().inflate(R.layout.dialog_settlement, null);
        Spinner spFrom = content.findViewById(R.id.spSettleFrom);
        Spinner spTo = content.findViewById(R.id.spSettleTo);
        EditText etAmount = content.findViewById(R.id.etSettleAmount);
        EditText etNote = content.findViewById(R.id.etSettleNote);

        ArrayAdapter<GroupDetail.Member> membersAdapter =
                new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, members);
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

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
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
                etAmount.setError(activity.getString(R.string.expense_amount_invalid));
                return;
            }
            if (fromMember.getUserId() == toMember.getUserId()) {
                Toast.makeText(activity, R.string.settle_same_person, Toast.LENGTH_SHORT).show();
                return;
            }
            // Regla 6.6: la registra quien paga o quien cobra.
            if (fromMember.getUserId() != me && toMember.getUserId() != me) {
                Toast.makeText(activity, R.string.settle_must_include_me, Toast.LENGTH_SHORT)
                        .show();
                return;
            }
            String note = etNote.getText().toString().trim();
            SettlementRequest request = new SettlementRequest(fromMember.getUserId(),
                    toMember.getUserId(), amount, DateUtils.toIso(Calendar.getInstance()),
                    note.isEmpty() ? null : note);
            btnSave.setEnabled(false);
            GroupRepository.getInstance(activity).createSettlement(groupId, request,
                    new RepositoryCallback<Settlement>() {
                        @Override
                        public void onSuccess(Settlement result) {
                            if (activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            dialog.dismiss();
                            Toast.makeText(activity, R.string.settle_done, Toast.LENGTH_SHORT)
                                    .show();
                            if (onSaved != null) {
                                onSaved.run();
                            }
                        }

                        @Override
                        public void onError(String message) {
                            if (activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            btnSave.setEnabled(true);
                            Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
                        }
                    });
        });
    }
}
