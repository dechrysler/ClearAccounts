package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.adapter.ExpenseAdapter;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;

/**
 * Pestaña «Gastos» del detalle de grupo (F22): la lista de gastos del grupo con el mismo
 * adaptador que la lista de Gastos (imagen, concepto, «Pagado por X» e importe).
 *
 * Es un Fragment para poder cambiar de pestaña con {@code replace} en el FragmentContainerView
 * (patrón del curso, sin ViewPager2). Los datos salen de SQLite a través de
 * {@link GroupRepository#getDetail}, así que la lista también se ve sin conexión.
 */
public class GroupExpensesFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo. */
    private static final String ARG_GROUP_ID = "groupId";

    private final List<ExpenseRow> rows = new ArrayList<>();
    private ExpenseAdapter adapter;

    /** Constructor vacío obligatorio: Android lo usa para recrear el fragment. */
    public GroupExpensesFragment() {
    }

    /**
     * Crea el fragment con el id del grupo en un Bundle de argumentos: el FragmentManager
     * conserva los argumentos al recrear el fragment (giro de pantalla, muerte del proceso).
     */
    public static GroupExpensesFragment newInstance(long groupId) {
        GroupExpensesFragment fragment = new GroupExpensesFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_GROUP_ID, groupId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_group_expenses, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ListView listView = view.findViewById(R.id.listGroupExpenses);
        listView.setEmptyView(view.findViewById(R.id.tvGroupExpensesEmpty));
        adapter = new ExpenseAdapter(requireContext(), rows);
        listView.setAdapter(adapter);
        // getItemId(position) es el id REAL del gasto: abrimos su detalle.
        listView.setOnItemClickListener((parent, itemView, position, id) -> {
            Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
            intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, id);
            startActivity(intent);
        });
    }

    /** Al volver a esta pestaña (o a la pantalla) se recargan los gastos de SQLite. */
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
        GroupRepository.getInstance(requireContext()).getDetail(groupId(),
                new RepositoryCallback<GroupDetail>() {
                    @Override
                    public void onSuccess(GroupDetail result) {
                        if (!isAdded() || result == null) {
                            return; // el fragment ya no está en pantalla
                        }
                        rows.clear();
                        rows.addAll(result.getExpenses());
                        adapter.notifyDataSetChanged();
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    private long groupId() {
        return requireArguments().getLong(ARG_GROUP_ID, -1L);
    }
}
