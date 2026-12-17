package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.adapter.PairHistoryAdapter;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.PairHistory;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.BalanceCalculator;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Historial entre dos miembros de un grupo (F24): «Tú y Ana», el saldo directo entre los
 * dos en grande, el botón «Registrar pago» y la lista por fecha de los gastos que crearon
 * la deuda y los pagos entre ambos.
 *
 * Cada importe de la lista lleva el signo con que cuenta en el saldo, así la suma de la
 * lista es el saldo que se ve arriba (especificación 4.10.2). Al pulsar un gasto se abre su
 * detalle; el botón de pago abre {@link SettlementDialogs} ya relleno con quién paga, quién
 * recibe y el importe que deja el saldo en 0. Con pulsación larga en un pago propio se borra
 * (F25, regla 6.6: solo quien lo registró, con conexión y confirmación). Se recarga en
 * {@code onResume} y tras registrar o borrar un pago. Los datos salen de SQLite a través de
 * {@link GroupRepository}, por lo que el historial también se ve sin conexión (registrar o
 * borrar un pago sí necesita conexión).
 */
public class PairHistoryActivity extends AppCompatActivity {

    /** Extra con el id del grupo. */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";
    /** Extra con el id de la otra persona del historial. */
    public static final String EXTRA_USER_ID = "es.upm.clearaccounts.EXTRA_USER_ID";

    private long groupId;
    private long otherUserId;
    private PairHistory history;
    private final List<PairHistory.Item> items = new ArrayList<>();
    private PairHistoryAdapter adapter;
    private MaterialToolbar toolbar;
    private TextView tvBalance;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_pair_history);
        // Ajuste de los insets para que el contenido no quede bajo las barras del sistema.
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
        otherUserId = getIntent().getLongExtra(EXTRA_USER_ID, -1L);
        if (groupId <= 0 || otherUserId <= 0) {
            finish();
            return;
        }

        toolbar = findViewById(R.id.toolbarPairHistory);
        toolbar.setNavigationOnClickListener(v -> finish());
        tvBalance = findViewById(R.id.tvPairBalance);
        findViewById(R.id.btnPairSettle).setOnClickListener(v -> openSettlementDialog());

        ListView listView = findViewById(R.id.listPairHistory);
        listView.setEmptyView(findViewById(R.id.tvPairHistoryEmpty));
        adapter = new PairHistoryAdapter(this, items);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            PairHistory.Item item = items.get(position);
            // Solo los gastos tienen pantalla de detalle; los pagos se borran con pulsación larga.
            if (item.getType() == PairHistory.Type.EXPENSE) {
                Intent intent = new Intent(this, ExpenseDetailActivity.class);
                intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, item.getId());
                startActivity(intent);
            }
        });
        // Pulsación larga: borrar un pago propio (F25). En los gastos no hace nada.
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            PairHistory.Item item = items.get(position);
            if (item.getType() != PairHistory.Type.SETTLEMENT) {
                return false;
            }
            confirmDeletePayment(item);
            return true;
        });
    }

    /** Recarga al volver (p. ej. si se ha editado o borrado un gasto en su detalle). */
    @Override
    protected void onResume() {
        super.onResume();
        loadHistory();
    }

    /** Pide a SQLite el saldo y la lista de movimientos con esa persona. */
    private void loadHistory() {
        GroupRepository.getInstance(this).getPairHistory(groupId, otherUserId,
                new RepositoryCallback<PairHistory>() {
                    @Override
                    public void onSuccess(PairHistory result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        history = result;
                        showHistory();
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /** Pinta el título, el saldo en grande y la lista de movimientos. */
    private void showHistory() {
        toolbar.setTitle(getString(R.string.pair_title, history.getOtherName()));
        long balance = history.getBalanceCents();
        if (balance > 0) {
            tvBalance.setText(getString(R.string.pair_balance_positive, history.getOtherName(),
                    Money.format(balance)));
            tvBalance.setTextColor(ContextCompat.getColor(this, R.color.login_primary));
        } else if (balance < 0) {
            tvBalance.setText(getString(R.string.pair_balance_negative, history.getOtherName(),
                    Money.format(-balance)));
            tvBalance.setTextColor(ContextCompat.getColor(this, R.color.danger));
        } else {
            tvBalance.setText(R.string.person_balance_zero);
            tvBalance.setTextColor(ContextCompat.getColor(this, R.color.text_body));
        }
        items.clear();
        items.addAll(history.getItems());
        adapter.notifyDataSetChanged();
    }

    /**
     * Abre el diálogo de registrar pago relleno para dejar el saldo a 0: si le debo, de mí a
     * él por |saldo|; si me debe, de él a mí; si estamos en paz, sin importe. Necesita
     * conexión porque el pago se envía al servidor. Los miembros salen de SQLite.
     */
    private void openSettlementDialog() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        long me = SessionManager.getInstance().getUserId();
        BalanceCalculator.Transfer suggested = null;
        if (history != null) {
            long balance = history.getBalanceCents();
            if (balance < 0) {
                suggested = new BalanceCalculator.Transfer(me, otherUserId, -balance);
            } else if (balance > 0) {
                suggested = new BalanceCalculator.Transfer(otherUserId, me, balance);
            }
        }
        final BalanceCalculator.Transfer transfer = suggested;
        GroupRepository.getInstance(this).getMembers(groupId,
                new RepositoryCallback<List<GroupDetail.Member>>() {
                    @Override
                    public void onSuccess(List<GroupDetail.Member> members) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        SettlementDialogs.show(PairHistoryActivity.this, groupId, members,
                                transfer, () -> loadHistory());
                    }

                    @Override
                    public void onError(String message) {
                        // Leer de SQLite no devuelve errores de red.
                    }
                });
    }

    /**
     * Borra un pago del historial (F25, regla 6.6): solo si lo registré yo, con conexión
     * (se borra en el servidor) y pidiendo confirmación, porque no se puede deshacer y los
     * saldos se recalculan.
     */
    private void confirmDeletePayment(PairHistory.Item item) {
        if (!item.isCreatedByMe()) {
            Toast.makeText(this, R.string.settlement_delete_not_mine, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.settlement_delete_confirm)
                .setPositiveButton(R.string.detail_delete,
                        (dialog, which) -> deletePayment(item.getId()))
                .setNegativeButton(R.string.register_cancel, null)
                .show();
    }

    /** Borra el pago en el servidor y, si va bien, recarga el saldo y el historial. */
    private void deletePayment(long settlementId) {
        GroupRepository.getInstance(this).deleteSettlement(settlementId,
                new RepositoryCallback<Void>() {
                    @Override
                    public void onSuccess(Void result) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(PairHistoryActivity.this, R.string.settlement_deleted,
                                Toast.LENGTH_SHORT).show();
                        loadHistory();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Toast.makeText(PairHistoryActivity.this, message, Toast.LENGTH_LONG)
                                .show();
                    }
                });
    }
}
