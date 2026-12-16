package es.upm.clearaccounts;

import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.User;
import es.upm.clearaccounts.data.repository.ImageRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.data.repository.SyncRepository;
import es.upm.clearaccounts.data.repository.UserRepository;
import es.upm.clearaccounts.session.SessionActions;
import es.upm.clearaccounts.sync.JobUtils;
import es.upm.clearaccounts.util.DateUtils;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.PhotoPicker;
import es.upm.clearaccounts.util.Settings;

/**
 * Pestaña «Perfil» (F17): mis datos y mi foto (cámara o galería), qué notificaciones
 * quiero recibir, el tema (claro / oscuro / del sistema), la última sincronización con el
 * botón «Sincronizar ahora» (lanza el JobService) y cerrar sesión.
 */
public class ProfileFragment extends Fragment implements Refreshable {

    private ImageView imgAvatar;
    private TextView tvName;
    private TextView tvEmail;
    private TextView tvLastSync;
    @Nullable
    private User me;

    // Campo: registra sus launchers antes de que se cree el fragment.
    private final PhotoPicker photoPicker = new PhotoPicker(this, this::uploadAvatar);

    public ProfileFragment(){
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,@Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        photoPicker.restoreState(savedInstanceState);
        imgAvatar = view.findViewById(R.id.imgProfileAvatar);
        tvName = view.findViewById(R.id.tvProfileName);
        tvEmail = view.findViewById(R.id.tvProfileEmail);
        tvLastSync = view.findViewById(R.id.tvProfileLastSync);

        view.findViewById(R.id.btnProfileEditName).setOnClickListener(v -> showEditNameDialog());
        view.findViewById(R.id.btnProfilePhoto).setOnClickListener(v -> showPhotoSourceDialog());

        // Preferencias de notificaciones (SharedPreferences).
        MaterialSwitch switchShared = view.findViewById(R.id.switchNotifyShared);
        MaterialSwitch switchSettlements = view.findViewById(R.id.switchNotifySettlements);
        switchShared.setChecked(Settings.notifySharedExpenses(requireContext()));
        switchSettlements.setChecked(Settings.notifySettlements(requireContext()));
        switchShared.setOnCheckedChangeListener((b, checked) ->
                Settings.setNotifySharedExpenses(requireContext(), checked));
        switchSettlements.setOnCheckedChangeListener((b, checked) ->
                Settings.setNotifySettlements(requireContext(), checked));

        // Tema: AppCompatDelegate cambia entre claro y oscuro y recrea las pantallas.
        MaterialButtonToggleGroup toggleTheme = view.findViewById(R.id.toggleTheme);
        int mode = Settings.themeMode(requireContext());
        toggleTheme.check(mode == AppCompatDelegate.MODE_NIGHT_NO ? R.id.btnThemeLight
                : mode == AppCompatDelegate.MODE_NIGHT_YES ? R.id.btnThemeDark : R.id.btnThemeSystem);
        toggleTheme.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            int newMode = checkedId == R.id.btnThemeLight ? AppCompatDelegate.MODE_NIGHT_NO
                    : checkedId == R.id.btnThemeDark ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            if (newMode != Settings.themeMode(requireContext())) {
                Settings.setThemeMode(requireContext(), newMode);
            }
        });

        view.findViewById(R.id.btnProfileSyncNow).setOnClickListener(v -> {
            if (!NetworkUtils.isOnline(requireContext())) {
                Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
                return;
            }
            // Pedimos al sistema un job de una sola vez (JobScheduler) y además sincronizamos
            // ya, para ver el resultado en pantalla al momento.
            JobUtils.scheduleSyncNow(requireContext());
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).syncNow(() -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), R.string.profile_synced, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });

        view.findViewById(R.id.btnProfileLogout).setOnClickListener(v ->
                new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.profile_logout)
                        .setMessage(R.string.profile_logout_message)
                        .setPositiveButton(R.string.profile_logout, (d, w) ->
                                SessionActions.logout(requireActivity()))
                        .setNegativeButton(R.string.register_cancel, null)
                        .show());
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        photoPicker.saveState(outState);
    }

    @Override
    public void refresh() {
        if (!isAdded() || tvName == null) {
            return;
        }
        long lastSync = SyncRepository.getInstance(requireContext()).getLastSyncAt();
        tvLastSync.setText(lastSync > 0
                ? getString(R.string.profile_last_sync, DateUtils.formatDateTime(lastSync))
                : getString(R.string.profile_never_synced));
        UserRepository.getInstance(requireContext()).getMe(new RepositoryCallback<User>() {
            @Override
            public void onSuccess(User user) {
                if (!isAdded() || user == null) {
                    return;
                }
                me = user;
                tvName.setText(user.getName());
                tvEmail.setText(user.getEmail());
                ImageLoader.get(requireContext()).load(user.getAvatarUrl(), imgAvatar, R.drawable.ic_person);
            }

            @Override
            public void onError(String message) {
            }
        });
    }

    private void showEditNameDialog() {
        if (me == null || !NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(me.getName());
        input.setSelection(input.getText().length());
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout container = new android.widget.FrameLayout(requireContext());
        container.setPadding(padding, 0, padding, 0);
        container.addView(input);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.profile_edit_name)
                .setView(container)
                .setPositiveButton(R.string.verify_button_save, (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.length() < 2 || name.length() > 40) {
                        Toast.makeText(requireContext(), R.string.register_name_invalid, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    saveProfile(name, me.getAvatarUrl());
                })
                .setNegativeButton(R.string.register_cancel, null)
                .show();
    }

    private void showPhotoSourceDialog() {
        if (me == null || !NetworkUtils.isOnline(requireContext())) {
            Toast.makeText(requireContext(), R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = {getString(R.string.group_photo_gallery), getString(R.string.group_photo_camera)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.profile_change_photo)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        photoPicker.pickFromGallery();
                    } else {
                        photoPicker.takePhoto(requireActivity());
                    }
                })
                .show();
    }

    /** Sube la foto elegida y la guarda como avatar (PUT /api/me). */
    private void uploadAvatar(Uri uri) {
        if (!isAdded() || me == null) {
            return;
        }
        Toast.makeText(requireContext(), R.string.profile_uploading, Toast.LENGTH_SHORT).show();
        ImageRepository.getInstance(requireContext()).upload(uri, new RepositoryCallback<String>() {
            @Override
            public void onSuccess(String url) {
                if (isAdded()) {
                    saveProfile(me.getName(), url);
                }
            }

            @Override
            public void onError(String message) {
                if (isAdded()) {
                    Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void saveProfile(String name, @Nullable String avatarUrl) {
        UserRepository.getInstance(requireContext()).updateMe(name, avatarUrl,
                new RepositoryCallback<User>() {
                    @Override
                    public void onSuccess(User user) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), R.string.profile_saved, Toast.LENGTH_SHORT).show();
                            refresh();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }
}
