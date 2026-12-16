package es.upm.clearaccounts;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.util.ArrayList;
import java.util.List;

import es.upm.clearaccounts.adapter.GroupAdapter;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.GroupRow;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.util.InviteCodes;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Pestaña «Grupos» (F07): mis grupos con su imagen y mi saldo, crear un grupo y unirse a
 * uno con el código de 6 dígitos o escaneando su QR con la cámara (F18).
 */
public class GroupsFragment extends Fragment implements Refreshable {

    private final List<GroupRow> rows = new ArrayList<>();
    private GroupAdapter adapter;
    @Nullable
    private AlertDialog joinDialog;

    /**
     * Escáner de QR (librería ZXing). La propia librería abre la cámara y pide el permiso;
     * nos devuelve el texto del QR, del que sacamos el código.
     */
    private final ActivityResultLauncher<ScanOptions> qrLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (!isAdded() || result.getContents() == null) {
                    return; // cancelado
                }
                String code = InviteCodes.extract(result.getContents());
                if (code == null) {
                    Toast.makeText(requireContext(), R.string.scan_qr_invalid, Toast.LENGTH_LONG).show();
                } else {
                    joinGroup(code);
                }
            });

    /*Constructor vacio*/
    public GroupsFragment(){
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,@Nullable ViewGroup container,@Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_groups, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        ListView listView = view.findViewById(R.id.listGroups);
        listView.setEmptyView(view.findViewById(R.id.tvGroupsEmpty));
        adapter = new GroupAdapter(requireContext(), rows);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, itemView, position, id) -> openGroup(id));

        MaterialButton btnOpenGroupForm =
                view.findViewById(R.id.btnOpenGroupForm);
        btnOpenGroupForm.setOnClickListener(v -> {
            if (!NetworkUtils.isOnline(requireContext())) {
                Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(
                    requireContext(), GroupFormActivity.class);
            startActivity(intent);
        });
        view.findViewById(R.id.btnJoinGroup).setOnClickListener(v -> showJoinDialog());

        SwipeRefreshLayout swipe = view.findViewById(R.id.swipeGroups);
        swipe.setOnRefreshListener(() -> {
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
    }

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
        GroupRepository.getInstance(requireContext()).getRows(new RepositoryCallback<List<GroupRow>>() {
            @Override
            public void onSuccess(List<GroupRow> result) {
                if (!isAdded()) {
                    return;
                }
                rows.clear();
                rows.addAll(result);
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void openGroup(long groupId) {
        Intent intent = new Intent(requireContext(), GroupDetailActivity.class);
        intent.putExtra(GroupDetailActivity.EXTRA_GROUP_ID, groupId);
        startActivity(intent);
    }

    /** Diálogo «Unirse»: escribir el código o escanear el QR. */
    private void showJoinDialog() {
        if (!NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        View content = getLayoutInflater().inflate(R.layout.dialog_join_group, null);
        EditText etCode = content.findViewById(R.id.etJoinCode);
        joinDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.join_title)
                .setView(content)
                .setPositiveButton(R.string.join_button, null)
                .setNegativeButton(R.string.register_cancel, null)
                .create();
        content.findViewById(R.id.btnJoinScan).setOnClickListener(v -> {
            joinDialog.dismiss();
            ScanOptions options = new ScanOptions();
            options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
            options.setPrompt(getString(R.string.scan_qr_prompt));
            options.setBeepEnabled(false);
            options.setOrientationLocked(true);
            qrLauncher.launch(options);
        });
        joinDialog.show();
        // Reasignamos el botón para que el diálogo no se cierre si el código es incorrecto.
        Button btnJoin = joinDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        btnJoin.setOnClickListener(v -> {
            String code = etCode.getText().toString().trim();
            if (!InviteCodes.isValid(code)) {
                etCode.setError(getString(R.string.join_code_invalid));
                return;
            }
            joinDialog.dismiss();
            joinGroup(code);
        });
    }

    /** Se une al grupo en el servidor y abre su detalle. */
    private void joinGroup(String code) {
        GroupRepository.getInstance(requireContext()).join(code, new RepositoryCallback<Group>() {
            @Override
            public void onSuccess(Group group) {
                if (!isAdded()) {
                    return;
                }
                Toast.makeText(requireContext(), getString(R.string.join_done, group.getName()),
                        Toast.LENGTH_SHORT).show();
                refresh();
                openGroup(group.getId());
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
}
