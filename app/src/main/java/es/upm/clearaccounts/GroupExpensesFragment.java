package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.adapter.ExpenseAdapter;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.repository.ExpenseFilter;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Pestaña «Gastos» del detalle de grupo (F22, F23): la lista de gastos del grupo con el
 * mismo adaptador que la lista de Gastos (imagen, concepto, «Pagado por X» e importe), con
 * búsqueda por concepto y filtros de mes, categoría y pagador.
 *
 * Es un Fragment para poder cambiar de pestaña con {@code replace} en el FragmentContainerView
 * (patrón del curso, sin ViewPager2). Los datos salen de SQLite a través de
 * {@link GroupRepository#getExpenseRows}, así que la lista y los filtros también funcionan
 * sin conexión.
 */
public class GroupExpensesFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo. */
    private static final String ARG_GROUP_ID = "groupId";
    /** Cuántos meses hacia atrás ofrece el filtro de mes. */
    private static final int MONTHS_IN_FILTER = 12;

    private final List<ExpenseRow> rows = new ArrayList<>();
    /** Claves "yyyy-MM" de los meses del filtro; la posición 0 («Todos») es null. */
    private final List<String> monthKeys = new ArrayList<>();
    /** Ids de las categorías del filtro; la posición 0 («Todas») es 0. */
    private final List<Long> categoryIds = new ArrayList<>();
    /** Ids del filtro «pagado por»; la posición 0 («Todos») es 0, luego «Tú» y cada miembro. */
    private final List<Long> payerIds = new ArrayList<>();

    private ExpenseAdapter adapter;
    private EditText etSearch;
    private Spinner spMonth;
    private Spinner spCategory;
    private Spinner spPayer;
    private TextView tvEmpty;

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

        tvEmpty = view.findViewById(R.id.tvGroupExpensesEmpty);
        ListView listView = view.findViewById(R.id.listGroupExpenses);
        listView.setEmptyView(tvEmpty);
        adapter = new ExpenseAdapter(requireContext(), rows);
        listView.setAdapter(adapter);
        // getItemId(position) es el id REAL del gasto: abrimos su detalle.
        listView.setOnItemClickListener((parent, itemView, position, id) -> {
            Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
            intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, id);
            startActivity(intent);
        });

        etSearch = view.findViewById(R.id.etGroupExpenseSearch);
        spMonth = view.findViewById(R.id.spGroupFilterMonth);
        spCategory = view.findViewById(R.id.spGroupFilterCategory);
        spPayer = view.findViewById(R.id.spGroupFilterPayer);
        setUpFilters();
    }

    /** Al volver a esta pestaña (o a la pantalla) se recargan los gastos de SQLite. */
    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    /**
     * Recarga los gastos del grupo con los filtros actuales (F23). Si el resultado está
     * vacío distingue entre un grupo sin gastos y unos filtros que no coinciden con ninguno.
     */
    @Override
    public void refresh() {
        if (!isAdded() || adapter == null || spMonth == null) {
            return;
        }
        final ExpenseFilter filter = currentFilter();
        final long payerId = currentPayerId();
        final boolean filtered = isFiltered(filter, payerId);
        final GroupRepository repository = GroupRepository.getInstance(requireContext());
        repository.getExpenseRows(groupId(), filter, payerId,
                new RepositoryCallback<List<ExpenseRow>>() {
                    @Override
                    public void onSuccess(List<ExpenseRow> result) {
                        if (!isAdded()) {
                            return; // el fragment ya no está en pantalla
                        }
                        rows.clear();
                        rows.addAll(result);
                        adapter.notifyDataSetChanged();
                        if (!result.isEmpty()) {
                            tvEmpty.setText(R.string.group_expenses_empty);
                            return;
                        }
                        if (!filtered) {
                            tvEmpty.setText(R.string.group_expenses_empty);
                            return;
                        }
                        // Con filtros activos, comprobamos si el grupo tiene algún gasto para
                        // distinguir «aún no hay gastos» de «ninguno coincide con los filtros».
                        repository.getExpenseRows(groupId(), ExpenseFilter.none(), 0,
                                new RepositoryCallback<List<ExpenseRow>>() {
                                    @Override
                                    public void onSuccess(List<ExpenseRow> all) {
                                        if (!isAdded()) {
                                            return;
                                        }
                                        tvEmpty.setText(all.isEmpty()
                                                ? R.string.group_expenses_empty
                                                : R.string.group_expenses_no_match);
                                    }

                                    @Override
                                    public void onError(String message) {
                                        // Leer de SQLite no devuelve errores de red.
                                    }
                                });
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /** Rellena la búsqueda y los tres desplegables; cualquier cambio recarga la lista. */
    private void setUpFilters() {
        // Mes: «Todos» + los últimos 12 meses.
        List<String> monthLabels = new ArrayList<>();
        monthLabels.add(getString(R.string.filter_all_months));
        monthKeys.clear();
        monthKeys.add(null);
        Calendar month = Calendar.getInstance();
        for (int i = 0; i < MONTHS_IN_FILTER; i++) {
            monthLabels.add(DateUtils.monthLabel(month));
            monthKeys.add(DateUtils.yearMonth(month));
            month.add(Calendar.MONTH, -1);
        }
        spMonth.setAdapter(spinnerAdapter(monthLabels));

        // Categoría: «Todas» + las categorías de SQLite, que se leen en segundo plano.
        List<String> categoryLabels = new ArrayList<>();
        categoryLabels.add(getString(R.string.filter_all_categories));
        categoryIds.clear();
        categoryIds.add(0L);
        ArrayAdapter<String> categoryAdapter = spinnerAdapter(categoryLabels);
        spCategory.setAdapter(categoryAdapter);
        ExpenseRepository.getInstance(requireContext()).getCategories(
                new RepositoryCallback<List<Category>>() {
                    @Override
                    public void onSuccess(List<Category> categories) {
                        if (!isAdded()) {
                            return;
                        }
                        for (Category category : categories) {
                            categoryLabels.add(category.getName());
                            categoryIds.add(category.getId());
                        }
                        categoryAdapter.notifyDataSetChanged();
                    }

                    @Override
                    public void onError(String message) {
                    }
                });

        // Pagado por: «Todos», «Tú» y cada otro miembro del grupo.
        List<String> payerLabels = new ArrayList<>();
        payerLabels.add(getString(R.string.group_balance_filter_all));
        payerIds.clear();
        payerIds.add(0L);
        ArrayAdapter<String> payerAdapter = spinnerAdapter(payerLabels);
        spPayer.setAdapter(payerAdapter);
        GroupRepository.getInstance(requireContext()).getMembers(groupId(),
                new RepositoryCallback<List<GroupDetail.Member>>() {
                    @Override
                    public void onSuccess(List<GroupDetail.Member> members) {
                        if (!isAdded()) {
                            return;
                        }
                        long me = SessionManager.getInstance().getUserId();
                        payerLabels.add(getString(R.string.you));
                        payerIds.add(me);
                        for (GroupDetail.Member member : members) {
                            if (member.getUserId() == me) {
                                continue;
                            }
                            payerLabels.add(member.getName());
                            payerIds.add(member.getUserId());
                        }
                        payerAdapter.notifyDataSetChanged();
                    }

                    @Override
                    public void onError(String message) {
                    }
                });

        AdapterView.OnItemSelectedListener reload = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refresh();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        };
        spMonth.setOnItemSelectedListener(reload);
        spCategory.setOnItemSelectedListener(reload);
        spPayer.setOnItemSelectedListener(reload);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refresh();
            }
        });
    }

    /** Lee el estado de los filtros de la pantalla (el tipo no se usa en un grupo). */
    private ExpenseFilter currentFilter() {
        int monthPos = spMonth.getSelectedItemPosition();
        int categoryPos = spCategory.getSelectedItemPosition();
        String yearMonth = monthPos > 0 && monthPos < monthKeys.size()
                ? monthKeys.get(monthPos) : null;
        long categoryId = categoryPos > 0 && categoryPos < categoryIds.size()
                ? categoryIds.get(categoryPos) : 0L;
        return new ExpenseFilter(etSearch.getText().toString(), yearMonth, categoryId,
                ExpenseFilter.Type.ALL);
    }

    /** Id del miembro elegido en «pagado por», o 0 si es «Todos». */
    private long currentPayerId() {
        int position = spPayer.getSelectedItemPosition();
        return position > 0 && position < payerIds.size() ? payerIds.get(position) : 0L;
    }

    /** true si hay algún filtro activo (para distinguir el texto vacío). */
    private static boolean isFiltered(ExpenseFilter filter, long payerId) {
        return payerId > 0
                || filter.getCategoryId() > 0
                || filter.getYearMonth() != null
                || (filter.getText() != null && !filter.getText().trim().isEmpty());
    }

    private ArrayAdapter<String> spinnerAdapter(List<String> items) {
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, items);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return spinnerAdapter;
    }

    private long groupId() {
        return requireArguments().getLong(ARG_GROUP_ID, -1L);
    }
}
