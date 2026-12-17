package es.upm.clearaccounts;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.adapter.ExpenseAdapter;
import es.upm.clearaccounts.adapter.PersonBalanceAdapter;
import es.upm.clearaccounts.adapter.SettlementAdapter;
import es.upm.clearaccounts.data.repository.ExpenseRepository;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.HomeDebts;
import es.upm.clearaccounts.data.repository.MonthSummary;
import es.upm.clearaccounts.data.repository.PersonBalance;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.data.repository.SettlementRow;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.view.DonutChartView;

/**
 * Pestaña «Inicio» (F16, F26): resumen del mes seleccionado (‹ mes ›): mi gasto, el reparto
 * por categoría en un gráfico circular, lo que me deben y debo en todos mis grupos, con
 * quién tengo deudas (persona y grupo), mis últimos pagos y los últimos movimientos. Todo se
 * calcula con los datos de SQLite (también sin conexión).
 */
public class HomeFragment extends Fragment implements Refreshable {

    private static final String STATE_MONTH = "home_month";

    /** Mes que se está mostrando (día 1). */
    private final Calendar month = Calendar.getInstance();
    private final List<ExpenseRow> latestRows = new ArrayList<>();
    private final List<PersonBalance> peopleRows = new ArrayList<>();
    private final List<SettlementRow> paymentRows = new ArrayList<>();

    private TextView tvMonth;
    private TextView tvTotal;
    private TextView tvDebts;
    private TextView tvEmpty;
    private DonutChartView donutChart;
    private LinearLayout layoutLegend;
    private LinearLayout layoutLatest;
    private ExpenseAdapter latestAdapter;
    private LinearLayout layoutPeople;
    private TextView tvPeopleEmpty;
    private PersonBalanceAdapter peopleAdapter;
    private LinearLayout layoutPayments;
    private TextView tvPaymentsEmpty;
    private SettlementAdapter paymentsAdapter;

    public HomeFragment(){
    }

    /*Creo la vista del Fragment a partir de su archivo XML*/
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,@Nullable ViewGroup container,@Nullable Bundle savedInstanceState) {
            return inflater.inflate(R.layout.fragment_home, container, false);
        }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        month.set(Calendar.DAY_OF_MONTH, 1);
        if (savedInstanceState != null) {
            month.setTimeInMillis(savedInstanceState.getLong(STATE_MONTH, month.getTimeInMillis()));
        }
        tvMonth = view.findViewById(R.id.tvHomeMonth);
        tvTotal = view.findViewById(R.id.tvHomeTotal);
        tvDebts = view.findViewById(R.id.tvHomeDebts);
        tvEmpty = view.findViewById(R.id.tvHomeEmpty);
        donutChart = view.findViewById(R.id.donutChart);
        layoutLegend = view.findViewById(R.id.layoutLegend);
        layoutLatest = view.findViewById(R.id.layoutLatest);
        // Reutilizamos el adaptador de la lista de Gastos para pintar las filas.
        latestAdapter = new ExpenseAdapter(requireContext(), latestRows);
        // F26: mismas filas que la pestaña Saldos y la pestaña Pagos del grupo.
        layoutPeople = view.findViewById(R.id.layoutHomePeople);
        tvPeopleEmpty = view.findViewById(R.id.tvHomePeopleEmpty);
        peopleAdapter = new PersonBalanceAdapter(requireContext(), peopleRows);
        layoutPayments = view.findViewById(R.id.layoutHomePayments);
        tvPaymentsEmpty = view.findViewById(R.id.tvHomePaymentsEmpty);
        paymentsAdapter = new SettlementAdapter(requireContext(), paymentRows);

        view.findViewById(R.id.btnPrevMonth).setOnClickListener(v -> {
            month.add(Calendar.MONTH, -1);
            refresh();
        });
        view.findViewById(R.id.btnNextMonth).setOnClickListener(v -> {
            month.add(Calendar.MONTH, 1);
            refresh();
        });
        view.findViewById(R.id.fabHomeAdd).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ExpenseFormActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(STATE_MONTH, month.getTimeInMillis());
    }

    @Override
    public void refresh() {
        if (!isAdded() || tvMonth == null) {
            return;
        }
        String label = DateUtils.monthLabel(month);
        // «diciembre 2026» → «Diciembre 2026»
        tvMonth.setText(label.substring(0, 1).toUpperCase() + label.substring(1));
        ExpenseRepository.getInstance(requireContext()).getMonthSummary(DateUtils.yearMonth(month),
                new RepositoryCallback<MonthSummary>() {
                    @Override
                    public void onSuccess(MonthSummary summary) {
                        if (isAdded()) {
                            showSummary(summary);
                        }
                    }

                    @Override
                    public void onError(String message) {
                    }
                });
        // F26: deudas por persona y últimos pagos (no dependen del mes elegido).
        GroupRepository.getInstance(requireContext()).getHomeDebts(
                new RepositoryCallback<HomeDebts>() {
                    @Override
                    public void onSuccess(HomeDebts debts) {
                        if (isAdded()) {
                            showDebts(debts);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /**
     * Pinta «Con quién» y «Últimos pagos». Como están dentro del ScrollView de Inicio, las
     * filas se añaden a un LinearLayout pidiéndoselas al adaptador (igual que los últimos
     * movimientos), en lugar de anidar un ListView.
     */
    private void showDebts(HomeDebts debts) {
        peopleRows.clear();
        peopleRows.addAll(debts.getPeople());
        layoutPeople.removeAllViews();
        for (int i = 0; i < peopleRows.size(); i++) {
            View row = peopleAdapter.getView(i, null, layoutPeople);
            PersonBalance person = peopleRows.get(i);
            // Pulsar una persona abre el historial entre los dos en ese grupo (F24).
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), PairHistoryActivity.class);
                intent.putExtra(PairHistoryActivity.EXTRA_GROUP_ID, person.getGroupId());
                intent.putExtra(PairHistoryActivity.EXTRA_USER_ID, person.getUserId());
                startActivity(intent);
            });
            layoutPeople.addView(row);
        }
        tvPeopleEmpty.setVisibility(peopleRows.isEmpty() ? View.VISIBLE : View.GONE);

        paymentRows.clear();
        paymentRows.addAll(debts.getLatestPayments());
        layoutPayments.removeAllViews();
        for (int i = 0; i < paymentRows.size(); i++) {
            View row = paymentsAdapter.getView(i, null, layoutPayments);
            long groupId = paymentRows.get(i).getGroupId();
            // Pulsar un pago abre su grupo directamente en la pestaña Pagos (F25).
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), GroupDetailActivity.class);
                intent.putExtra(GroupDetailActivity.EXTRA_GROUP_ID, groupId);
                intent.putExtra(GroupDetailActivity.EXTRA_TAB, GroupDetailActivity.TAB_PAYMENTS);
                startActivity(intent);
            });
            layoutPayments.addView(row);
        }
        tvPaymentsEmpty.setVisibility(paymentRows.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showSummary(MonthSummary summary) {
        tvTotal.setText(Money.format(summary.getTotalCents()));
        donutChart.setSlices(summary.getSlices());

        // Leyenda: «● Restaurantes  48,50 €»
        layoutLegend.removeAllViews();
        for (MonthSummary.Slice slice : summary.getSlices()) {
            TextView item = new TextView(requireContext());
            item.setText(getString(R.string.home_legend_item, slice.getName(),
                    Money.format(slice.getAmountCents())));
            item.setTextColor(requireContext().getColor(R.color.text_body));
            item.setCompoundDrawablePadding(12);
            item.setPadding(0, 6, 0, 6);
            android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dot.setSize(28, 28);
            try {
                dot.setColor(Color.parseColor(slice.getColorHex()));
            } catch (IllegalArgumentException e) {
                dot.setColor(Color.GRAY);
            }
            item.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
            layoutLegend.addView(item);
        }

        tvDebts.setText(getString(R.string.home_debts, Money.format(summary.getOwedToMeCents()),
                Money.format(summary.getIOweCents())));

        // Últimos movimientos con el mismo adaptador que la lista de Gastos.
        latestRows.clear();
        latestRows.addAll(summary.getLatest());
        layoutLatest.removeAllViews();
        for (int i = 0; i < latestRows.size(); i++) {
            View row = latestAdapter.getView(i, null, layoutLatest);
            long expenseId = latestRows.get(i).getExpenseId();
            row.setOnClickListener(v -> {
                Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
                intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, expenseId);
                startActivity(intent);
            });
            layoutLatest.addView(row);
        }
        tvEmpty.setVisibility(latestRows.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
