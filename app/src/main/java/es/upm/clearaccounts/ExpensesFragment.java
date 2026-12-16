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

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.adapter.ExpenseAdapter;
import es.upm.clearaccounts.data.model.Category;
import es.upm.clearaccounts.data.repository.ExpenseFilter;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Pestaña «Gastos» (F04): historial de mis gastos personales y de los compartidos en los
 * que participo, con búsqueda y filtros.
 *
 * Es el requisito mínimo «custom ListView con información descargada del servidor (con
 * multimedia)»: los datos llegan del servidor por la sincronización, se guardan en SQLite y
 * esta lista los lee de SQLite (por eso también funciona sin conexión). Cada fila muestra
 * una imagen del servidor (ticket o icono de categoría).
 */
public class ExpensesFragment extends Fragment implements Refreshable {

    private static final int MONTHS_IN_FILTER = 12;

    private final List<ExpenseRow> rows = new ArrayList<>();
    /** Claves "yyyy-MM" de los meses del filtro; la posición 0 («Todos») es null. */
    private final List<String> monthKeys = new ArrayList<>();
    /** Ids de las categorías del filtro; la posición 0 («Todas») es 0. */
    private final List<Long> categoryIds = new ArrayList<>();

    private ExpenseAdapter adapter;
    private EditText etSearch;
    private Spinner spMonth;
    private Spinner spCategory;
    private Spinner spType;
    private SwipeRefreshLayout swipe;

    public ExpensesFragment() {
        // Constructor vacío obligatorio: Android lo usa para recrear el fragment.
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_expenses, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ListView listView = view.findViewById(R.id.listExpenses);
        listView.setEmptyView(view.findViewById(R.id.tvExpensesEmpty));
        adapter = new ExpenseAdapter(requireContext(), rows);
        listView.setAdapter(adapter);
        // id = getItemId(position) = id real del gasto.
        listView.setOnItemClickListener((parent, itemView, position, id) -> {
            Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
            intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, id);
            startActivity(intent);
        });

        etSearch = view.findViewById(R.id.etExpenseSearch);
        spMonth = view.findViewById(R.id.spFilterMonth);
        spCategory = view.findViewById(R.id.spFilterCategory);
        spType = view.findViewById(R.id.spFilterType);
        setUpFilters();

        swipe = view.findViewById(R.id.swipeExpenses);
        swipe.setOnRefreshListener(() -> {
            // La sincronización la hace MainActivity, que después llama a refresh().
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncNow(() -> {
                    if (isAdded()) {
                        swipe.setRefreshing(false);
                    }
                });
            } else {
                swipe.setRefreshing(false);
            }
        });

        FloatingActionButton fab = view.findViewById(R.id.fabAddExpense);
        fab.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ExpenseFormActivity.class)));
    }

    /** Recargamos al volver (p. ej. tras crear o editar un gasto en otra pantalla). */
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
        ExpenseRepository.getInstance(requireContext()).getRows(currentFilter(),
                new RepositoryCallback<List<ExpenseRow>>() {
                    @Override
                    public void onSuccess(List<ExpenseRow> result) {
                        if (!isAdded()) {
                            return; // el fragment ya no está en pantalla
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

    /** Rellena los tres desplegables y recarga la lista cuando cambia cualquiera. */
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

        // Tipo.
        spType.setAdapter(spinnerAdapter(java.util.Arrays.asList(
                getString(R.string.filter_all_types),
                getString(R.string.filter_personal),
                getString(R.string.filter_shared))));

        // Categoría: se cargan de SQLite en segundo plano.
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
        spType.setOnItemSelectedListener(reload);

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

    /** Lee el estado de los filtros de la pantalla. */
    private ExpenseFilter currentFilter() {
        int monthPos = spMonth.getSelectedItemPosition();
        int categoryPos = spCategory.getSelectedItemPosition();
        int typePos = spType.getSelectedItemPosition();
        String yearMonth = monthPos > 0 && monthPos < monthKeys.size() ? monthKeys.get(monthPos) : null;
        long categoryId = categoryPos > 0 && categoryPos < categoryIds.size()
                ? categoryIds.get(categoryPos) : 0L;
        ExpenseFilter.Type type = typePos == 1 ? ExpenseFilter.Type.PERSONAL
                : typePos == 2 ? ExpenseFilter.Type.SHARED : ExpenseFilter.Type.ALL;
        return new ExpenseFilter(etSearch.getText().toString(), yearMonth, categoryId, type);
    }

    private ArrayAdapter<String> spinnerAdapter(List<String> items) {
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, items);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return spinnerAdapter;
    }
}
