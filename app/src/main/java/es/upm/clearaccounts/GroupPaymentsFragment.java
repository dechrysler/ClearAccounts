package es.upm.clearaccounts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.adapter.SettlementAdapter;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.data.repository.SettlementRow;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Pestaña «Pagos» del detalle de grupo (F22, F25): el historial de todas las liquidaciones
 * del grupo, de la más reciente a la más antigua, con un Spinner para filtrar por persona
 * (Todos · Tú · «Con Ana»…).
 *
 * Es una lista de consulta: pulsar una fila no hace nada. Con pulsación larga se borra un
 * pago, pero solo si lo registré yo, con conexión y pidiendo confirmación (especificación
 * 6.6). Tras borrarlo se recarga la lista y la cabecera del grupo, porque los saldos cambian.
 * Los datos salen de SQLite a través de {@link GroupRepository}, así que se ven sin conexión.
 */
public class GroupPaymentsFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo. */
    private static final String ARG_GROUP_ID = "groupId";

    private final List<SettlementRow> rows = new ArrayList<>();
    /**
     * Id de persona de cada opción del Spinner, en el mismo orden: 0 = todos, mi id = «Tú» y
     * el de cada otro miembro = «Con Ana».
     */
    private final List<Long> filterUserIds = new ArrayList<>();

    private SettlementAdapter adapter;
    private Spinner spFilter;
    private AdapterView.OnItemSelectedListener filterListener;
    /** true cuando el Spinner ya tiene sus opciones (los miembros se leen una sola vez). */
    private boolean filterReady;

    /** Constructor vacío obligatorio: Android lo usa para recrear el fragment. */
    public GroupPaymentsFragment() {
    }

    /** Crea el fragment con el id del grupo en un Bundle de argumentos. */
    public static GroupPaymentsFragment newInstance(long groupId) {
        GroupPaymentsFragment fragment = new GroupPaymentsFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_GROUP_ID, groupId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_group_payments, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ListView listView = view.findViewById(R.id.listGroupPayments);
        listView.setEmptyView(view.findViewById(R.id.tvGroupPaymentsEmpty));
        adapter = new SettlementAdapter(requireContext(), rows);
        listView.setAdapter(adapter);
        // Pulsar no hace nada (es una lista de consulta); la pulsación larga borra un pago.
        listView.setOnItemLongClickListener((parent, itemView, position, id) -> {
            if (position < 0 || position >= rows.size()) {
                return false;
            }
            confirmDelete(rows.get(position));
            return true;
        });

        spFilter = view.findViewById(R.id.spGroupPaymentsFilter);
        filterListener = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View selectedView, int position,
                    long selectedId) {
                loadPayments();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };
    }

    /** Al volver a la pestaña se recarga el historial con los datos de SQLite. */
    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void refresh() {
        if (!isAdded() || adapter == null) {
            return;
        }
        if (filterReady) {
            loadPayments();
        } else {
            // La primera vez hay que leer los miembros para poder rellenar el filtro.
            loadFilterOptions();
        }
    }

    /** Pide a SQLite los miembros del grupo para construir las opciones del Spinner. */
    private void loadFilterOptions() {
        GroupRepository.getInstance(requireContext()).getMembers(groupId(),
                new RepositoryCallback<List<GroupDetail.Member>>() {
                    @Override
                    public void onSuccess(List<GroupDetail.Member> result) {
                        if (!isAdded() || adapter == null) {
                            return; // el fragment ya no está en pantalla
                        }
                        buildFilter(result);
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /** Rellena el Spinner con «Todos», «Tú» y «Con <miembro>» y carga la lista. */
    private void buildFilter(List<GroupDetail.Member> members) {
        long me = SessionManager.getInstance().getUserId();
        List<String> options = new ArrayList<>();
        filterUserIds.clear();
        options.add(getString(R.string.group_balance_filter_all));
        filterUserIds.add(0L);
        options.add(getString(R.string.you));
        filterUserIds.add(me);
        for (GroupDetail.Member member : members) {
            if (member.getUserId() == me) {
                continue;
            }
            options.add(getString(R.string.settlement_filter_with, member.getName()));
            filterUserIds.add(member.getUserId());
        }

        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, options);
        filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        // Sin listener mientras se pone el adaptador: setAdapter dispara onItemSelected y no
        // queremos cargar la lista dos veces. Después lo conectamos y cargamos una sola vez.
        spFilter.setOnItemSelectedListener(null);
        spFilter.setAdapter(filterAdapter);
        spFilter.setOnItemSelectedListener(filterListener);
        filterReady = true;
        loadPayments();
    }

    /** Carga los pagos del grupo filtrados por la persona elegida en el Spinner. */
    private void loadPayments() {
        if (!isAdded() || adapter == null || spFilter == null) {
            return;
        }
        int position = spFilter.getSelectedItemPosition();
        // La posición 0 («Todos») y una posición aún no válida equivalen a sin filtro.
        long personId = position >= 0 && position < filterUserIds.size()
                ? filterUserIds.get(position) : 0L;
        GroupRepository.getInstance(requireContext()).getPayments(groupId(), personId,
                new RepositoryCallback<List<SettlementRow>>() {
                    @Override
                    public void onSuccess(List<SettlementRow> result) {
                        if (!isAdded()) {
                            return;
                        }
                        rows.clear();
                        rows.addAll(result);
                        adapter.notifyDataSetChanged();
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /**
     * Comprueba si se puede borrar el pago y, si sí, pide confirmación (regla 6.6): solo lo
     * borra quien lo registró, hace falta conexión porque se borra en el servidor y la
     * acción no se puede deshacer.
     */
    private void confirmDelete(SettlementRow row) {
        if (!row.isCreatedByMe()) {
            Toast.makeText(requireContext(), R.string.settlement_delete_not_mine,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.settlement_delete_confirm)
                .setPositiveButton(R.string.detail_delete,
                        (dialog, which) -> deletePayment(row.getId()))
                .setNegativeButton(R.string.register_cancel, null)
                .show();
    }

    /** Borra el pago en el servidor y, si va bien, recarga la lista y la cabecera del grupo. */
    private void deletePayment(long settlementId) {
        GroupRepository.getInstance(requireContext()).deleteSettlement(settlementId,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (!isAdded()) {
                            return;
                        }
                        Toast.makeText(requireContext(), R.string.settlement_deleted,
                                Toast.LENGTH_SHORT).show();
                        refresh();
                        // El pago afecta a los saldos: la Activity repinta su cabecera.
                        if (getActivity() instanceof GroupDetailActivity) {
                            ((GroupDetailActivity) requireActivity()).refreshHeader();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (!isAdded()) {
                            return;
                        }
                        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private long groupId() {
        return requireArguments().getLong(ARG_GROUP_ID, -1L);
    }
}
