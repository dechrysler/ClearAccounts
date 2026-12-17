package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;

import es.upm.clearaccounts.adapter.GroupAdapter;
import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Detalle de un grupo (F10, F13, F22): barra con el nombre y el acceso a la información del
 * grupo, cabecera compacta (imagen, resumen y mi saldo) y tres pestañas: Gastos, Saldos y
 * Pagos. Cada pestaña es un Fragment que se muestra con {@code replace} en el
 * FragmentContainerView; las deudas, Invitar, Compartir resumen y Editar están ahora en
 * {@link GroupInfoActivity}.
 *
 * Aquí se quedan: cargar el detalle del grupo (SQLite) para la cabecera y el diálogo de
 * registrar un pago (que también usan las pestañas Saldos y, más adelante, el historial).
 * Los saldos se calculan en el móvil con {@link BalanceCalculator}, así que se ven también
 * sin conexión.
 */
public class GroupDetailActivity extends AppCompatActivity {

    /** Extra con el id del grupo a mostrar. */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";
    /** Extra opcional con la pestaña con la que se abre: 0 Gastos, 1 Saldos, 2 Pagos. */
    public static final String EXTRA_TAB = "es.upm.clearaccounts.EXTRA_TAB";

    /** Clave con la que se guarda la pestaña elegida al girar la pantalla. */
    private static final String STATE_TAB = "selected_tab";
    /** Valores de {@link #EXTRA_TAB}: así quien abre el grupo no escribe números sueltos. */
    public static final int TAB_EXPENSES = 0;
    public static final int TAB_BALANCES = 1;
    public static final int TAB_PAYMENTS = 2;

    private long groupId;
    private GroupDetail detail;
    private MaterialToolbar toolbar;
    private View header;
    private TabLayout tabs;
    private int currentTab = TAB_EXPENSES;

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

        header = findViewById(R.id.headerGroupDetail);
        toolbar = findViewById(R.id.toolbarGroupDetail);
        tabs = findViewById(R.id.tabsGroupDetail);

        // El tema es NoActionBar: la barra se configura aquí, sin setSupportActionBar.
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.menu_group_detail);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.actionGroupInfo) {
                Intent intent = new Intent(this, GroupInfoActivity.class);
                intent.putExtra(GroupInfoActivity.EXTRA_GROUP_ID, groupId);
                startActivity(intent);
                return true;
            }
            return false;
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

        setUpTabs(savedInstanceState);
    }

    /**
     * Prepara las tres pestañas y muestra la que toca. Si la pantalla se está recreando
     * (savedInstanceState != null) el FragmentManager ya ha restaurado el fragment en su
     * contenedor: solo se marca la pestaña, sin hacer un replace nuevo.
     */
    private void setUpTabs(@Nullable Bundle savedInstanceState) {
        tabs.addTab(tabs.newTab().setText(R.string.group_tab_expenses));
        tabs.addTab(tabs.newTab().setText(R.string.group_tab_balances));
        tabs.addTab(tabs.newTab().setText(R.string.group_tab_payments));

        // Pestaña inicial: la guardada al recrear o, si no, la del extra EXTRA_TAB.
        int initialTab = savedInstanceState != null
                ? savedInstanceState.getInt(STATE_TAB, TAB_EXPENSES)
                : getIntent().getIntExtra(EXTRA_TAB, TAB_EXPENSES);
        if (initialTab < TAB_EXPENSES || initialTab > TAB_PAYMENTS) {
            initialTab = TAB_EXPENSES;
        }
        currentTab = initialTab;

        // Seleccionamos la pestaña ANTES de escuchar los cambios para que la selección
        // inicial no dispare un replace (al recrear, el fragment restaurado ya está dentro).
        tabs.selectTab(tabs.getTabAt(initialTab));

        tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                showTab(currentTab);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        if (savedInstanceState == null) {
            showTab(initialTab);
        }
    }

    /** Guarda la pestaña elegida para recuperarla al girar la pantalla. */
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, currentTab);
    }

    /**
     * Cambia el fragment de la pestaña con {@code replace} en el FragmentContainerView (el
     * patrón del curso, sin ViewPager2). Cada fragment recibe el id del grupo en su Bundle.
     */
    private void showTab(int position) {
        Fragment fragment;
        if (position == TAB_BALANCES) {
            fragment = GroupBalancesFragment.newInstance(groupId);
        } else if (position == TAB_PAYMENTS) {
            fragment = GroupPaymentsFragment.newInstance(groupId);
        } else {
            fragment = GroupExpensesFragment.newInstance(groupId);
        }
        getSupportFragmentManager()
                .beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.groupTabContainer, fragment)
                .commit();
    }

    /** Al volver recargamos la cabecera y la pestaña visible (p. ej. tras añadir un gasto). */
    @Override
    protected void onResume() {
        super.onResume();
        loadDetail();
        refreshVisibleTab();
    }

    /** Pide a la pestaña visible que vuelva a leer SQLite (si implementa Refreshable). */
    private void refreshVisibleTab() {
        Fragment current = getSupportFragmentManager().findFragmentById(R.id.groupTabContainer);
        if (current instanceof Refreshable) {
            ((Refreshable) current).refresh();
        }
    }

    /**
     * Vuelve a leer el detalle del grupo y repinta la cabecera, porque mi saldo y el total
     * cambian al registrar o borrar un pago. Es público porque la pestaña Pagos se lo pide a
     * la Activity tras borrar un pago (F25).
     */
    public void refreshHeader() {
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

    /** Pinta la cabecera compacta: nombre en la barra, imagen, resumen y mi saldo. */
    private void showDetail() {
        Group group = detail.getGroup();
        toolbar.setTitle(group.getName());
        ImageLoader.get(this).load(group.getImageUrl(),
                header.findViewById(R.id.imgGroupDetail), R.drawable.ic_group);
        int members = detail.getMembers().size();
        ((TextView) header.findViewById(R.id.tvGroupDetailSummary)).setText(getString(
                R.string.group_summary,
                getResources().getQuantityString(R.plurals.group_members_count, members, members),
                Money.format(detail.getTotalCents())));
        GroupAdapter.bindBalance(this, header.findViewById(R.id.tvGroupDetailBalance),
                detail.getMyBalanceCents());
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
     *
     * Es público porque la pestaña Saldos (GroupBalancesFragment) se lo pide a la Activity
     * con {@code ((GroupDetailActivity) requireActivity()).showSettlementDialog(transfer)}.
     * El diálogo en sí vive en {@link SettlementDialogs}.
     */
    public void showSettlementDialog(@Nullable BalanceCalculator.Transfer suggested) {
        if (detail == null) {
            return;
        }
        SettlementDialogs.show(this, groupId, detail.getMembers(), suggested, () -> {
            // El pago cambia los saldos: recargamos cabecera y pestaña visible.
            loadDetail();
            refreshVisibleTab();
        });
    }
}
