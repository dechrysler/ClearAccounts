package es.upm.clearaccounts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Pestaña «Saldos» del detalle de grupo (F22): de momento muestra la sección «Pagos
 * sugeridos» con las deudas simplificadas del grupo (quién paga a quién).
 *
 * Pulsar una deuda en la que participo abre el diálogo de registrar pago ya relleno: el
 * diálogo vive en la Activity del grupo, así que el fragment se lo pide con
 * {@link GroupDetailActivity#showSettlementDialog}. Los saldos por persona llegan en F24.
 */
public class GroupBalancesFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo. */
    private static final String ARG_GROUP_ID = "groupId";

    private LinearLayout layoutSuggestedPayments;

    /** Constructor vacío obligatorio: Android lo usa para recrear el fragment. */
    public GroupBalancesFragment() {
    }

    /** Crea el fragment con el id del grupo en un Bundle de argumentos. */
    public static GroupBalancesFragment newInstance(long groupId) {
        GroupBalancesFragment fragment = new GroupBalancesFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_GROUP_ID, groupId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_group_balances, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        layoutSuggestedPayments = view.findViewById(R.id.layoutSuggestedPayments);
    }

    /** Al volver a la pestaña se recalculan las deudas con los datos de SQLite. */
    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void refresh() {
        if (!isAdded() || layoutSuggestedPayments == null) {
            return;
        }
        GroupRepository.getInstance(requireContext()).getDetail(groupId(),
                new RepositoryCallback<GroupDetail>() {
                    @Override
                    public void onSuccess(GroupDetail result) {
                        if (!isAdded() || result == null) {
                            return;
                        }
                        showSuggestedPayments(result);
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /** Pinta una fila por pago sugerido; las que incluyen un pago mío son pulsables. */
    private void showSuggestedPayments(GroupDetail detail) {
        layoutSuggestedPayments.removeAllViews();
        long me = SessionManager.getInstance().getUserId();
        if (detail.getDebts().isEmpty()) {
            addDebtRow(getString(R.string.group_debts_none), "", null);
            return;
        }
        for (GroupDetail.Debt debt : detail.getDebts()) {
            BalanceCalculator.Transfer transfer = debt.getTransfer();
            boolean mine = transfer.getFromUserId() == me || transfer.getToUserId() == me;
            addDebtRow(getString(R.string.group_debt_row, debt.getFromName(), debt.getToName()),
                    Money.format(transfer.getAmountCents()),
                    mine ? v -> openSettlementDialog(transfer) : null);
        }
    }

    /**
     * Registra un pago a partir de una deuda sugerida. Hay que estar conectado porque el pago
     * se guarda en el servidor; el diálogo lo abre la Activity del grupo.
     */
    private void openSettlementDialog(BalanceCalculator.Transfer transfer) {
        if (!NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        if (getActivity() instanceof GroupDetailActivity) {
            ((GroupDetailActivity) requireActivity()).showSettlementDialog(transfer);
        }
    }

    /** Añade una fila «etiqueta ··· valor» (item_detail_row); si onClick != null, es pulsable. */
    private void addDebtRow(String label, String value, @Nullable View.OnClickListener onClick) {
        View row = getLayoutInflater().inflate(R.layout.item_detail_row,
                layoutSuggestedPayments, false);
        ((TextView) row.findViewById(R.id.tvRowLabel)).setText(label);
        ((TextView) row.findViewById(R.id.tvRowValue)).setText(value);
        if (onClick != null) {
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setOnClickListener(onClick);
        }
        layoutSuggestedPayments.addView(row);
    }

    private long groupId() {
        return requireArguments().getLong(ARG_GROUP_ID, -1L);
    }
}
