package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.Calendar;
import java.util.List;

import es.upm.clearaccounts.adapter.GroupAdapter;
import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.model.Settlement;
import es.upm.clearaccounts.data.remote.dto.SettlementRequest;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.DateUtils;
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
    private static final int TAB_EXPENSES = 0;
    private static final int TAB_BALANCES = 1;
    private static final int TAB_PAYMENTS = 2;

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
     */
    public void showSettlementDialog(@Nullable BalanceCalculator.Transfer suggested) {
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
                            // El pago cambia los saldos: recargamos cabecera y pestaña visible.
                            loadDetail();
                            refreshVisibleTab();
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
}
