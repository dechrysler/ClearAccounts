package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.adapter.PersonBalanceAdapter;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.PersonBalance;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Pestaña «Saldos» del detalle de grupo (F22, F24).
 *
 * Arriba, como cabecera del ListView (addHeaderView), están los «Pagos sugeridos»: las
 * deudas simplificadas del grupo. Pulsar una en la que participo abre el diálogo de pago
 * relleno (se lo pide a la Activity con {@link GroupDetailActivity#showSettlementDialog}).
 * Debajo, una fila por cada otro miembro con el saldo directo entre los dos (especificación
 * 6.5, calculado por {@link BalanceCalculator#pairwise}), filtrable en memoria con el
 * Spinner (Todos · Te deben · Debes · En paz). Pulsar una persona abre su historial.
 *
 * Todo sale de SQLite a través de {@link GroupRepository}, así que se ve sin conexión.
 */
public class GroupBalancesFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo. */
    private static final String ARG_GROUP_ID = "groupId";

    /** Posiciones del Spinner de filtro (mismo orden que group_balance_filter_options). */
    private static final int FILTER_ALL = 0;
    private static final int FILTER_OWED = 1;
    private static final int FILTER_OWE = 2;
    private static final int FILTER_EVEN = 3;

    private final List<PersonBalance> allPeople = new ArrayList<>();
    /** Lista que pinta el adaptador: es allPeople filtrada en memoria. */
    private final List<PersonBalance> visiblePeople = new ArrayList<>();

    private LinearLayout layoutSuggestedPayments;
    private PersonBalanceAdapter adapter;
    private Spinner spFilter;
    private ListView listView;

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
        listView = view.findViewById(R.id.listGroupBalances);

        // La cabecera con los pagos sugeridos se añade al ListView antes de poner el adaptador.
        View header = getLayoutInflater().inflate(R.layout.header_group_balances, listView, false);
        layoutSuggestedPayments = header.findViewById(R.id.layoutSuggestedPayments);
        listView.addHeaderView(header, null, false);

        adapter = new PersonBalanceAdapter(requireContext(), visiblePeople);
        listView.setAdapter(adapter);
        // La posición de la lista incluye la cabecera: descontamos su número para saber la fila.
        listView.setOnItemClickListener((parent, itemView, position, id) -> {
            int index = position - listView.getHeaderViewsCount();
            if (index < 0 || index >= visiblePeople.size()) {
                return;
            }
            PersonBalance person = visiblePeople.get(index);
            Intent intent = new Intent(requireContext(), PairHistoryActivity.class);
            intent.putExtra(PairHistoryActivity.EXTRA_GROUP_ID, person.getGroupId());
            intent.putExtra(PairHistoryActivity.EXTRA_USER_ID, person.getUserId());
            startActivity(intent);
        });

        spFilter = view.findViewById(R.id.spGroupBalanceFilter);
        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item,
                getResources().getStringArray(R.array.group_balance_filter_options));
        filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilter.setAdapter(filterAdapter);
        spFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View selectedView, int position,
                    long selectedId) {
                applyFilter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /** Al volver a la pestaña se recalculan los saldos con los datos de SQLite. */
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
        GroupRepository repository = GroupRepository.getInstance(requireContext());
        repository.getDetail(groupId(), new RepositoryCallback<GroupDetail>() {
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
        repository.getPersonBalances(groupId(), new RepositoryCallback<List<PersonBalance>>() {
            @Override
            public void onSuccess(List<PersonBalance> result) {
                if (!isAdded()) {
                    return;
                }
                allPeople.clear();
                allPeople.addAll(result);
                applyFilter();
            }

            @Override
            public void onError(String message) {
                // Leer de SQLite no devuelve errores de red.
            }
        });
    }

    /** Filtra en memoria la lista ya cargada según el Spinner y refresca el adaptador. */
    private void applyFilter() {
        if (spFilter == null || adapter == null) {
            return;
        }
        int filter = spFilter.getSelectedItemPosition();
        if (filter < 0) {
            filter = FILTER_ALL;
        }
        visiblePeople.clear();
        for (PersonBalance person : allPeople) {
            long amount = person.getAmountCents();
            boolean include = filter == FILTER_ALL
                    || (filter == FILTER_OWED && amount > 0)
                    || (filter == FILTER_OWE && amount < 0)
                    || (filter == FILTER_EVEN && amount == 0);
            if (include) {
                visiblePeople.add(person);
            }
        }
        adapter.notifyDataSetChanged();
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
