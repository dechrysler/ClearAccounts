package es.upm.clearaccounts;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.journeyapps.barcodescanner.BarcodeEncoder;

import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.repository.GroupDetail;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.InviteCodes;
import es.upm.clearaccounts.util.Labels;
import es.upm.clearaccounts.util.NetworkUtils;
import es.upm.clearaccounts.util.ShareUtils;

/**
 * Información de un grupo (F22): imagen, nombre, tipo, resumen y la lista de miembros con
 * su foto de perfil (y la marca «Creador» en quien lo creó). Desde aquí se invita (código,
 * QR y enlace), se comparte el resumen como texto y, si soy el creador, se edita el grupo.
 *
 * Todo sale de SQLite a través de {@link GroupRepository#getDetail}, así que se ve también
 * sin conexión; invitar, compartir y editar no necesitan conexión para abrirse (editar pide
 * conexión al guardar).
 */
public class GroupInfoActivity extends AppCompatActivity {

    /** Extra con el id del grupo a mostrar. */
    public static final String EXTRA_GROUP_ID = "es.upm.clearaccounts.EXTRA_GROUP_ID";
    private static final String TAG = "GroupInfoActivity";
    private static final int QR_SIZE_PX = 600;

    private long groupId;
    private GroupDetail detail;
    private View btnEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_group_info);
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
        if (groupId <= 0) {
            finish();
            return;
        }

        MaterialToolbar toolbar = findViewById(R.id.toolbarGroupInfo);
        toolbar.setNavigationOnClickListener(v -> finish());

        findViewById(R.id.btnGroupInvite).setOnClickListener(v -> showInviteDialog());
        findViewById(R.id.btnGroupShareSummary).setOnClickListener(v -> shareSummary());
        btnEdit = findViewById(R.id.btnGroupEdit);
        btnEdit.setOnClickListener(v -> {
            if (requireOnline()) {
                Intent intent = new Intent(this, GroupFormActivity.class);
                intent.putExtra(GroupFormActivity.EXTRA_GROUP_ID, groupId);
                startActivity(intent);
            }
        });
    }

    /** Recarga al volver: si se ha editado el grupo, el nombre, la imagen o el tipo cambian. */
    @Override
    protected void onResume() {
        super.onResume();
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
                    Toast.makeText(GroupInfoActivity.this, R.string.group_not_found,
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

    /** Pinta la cabecera, el código de invitación, los botones y la lista de miembros. */
    private void showDetail() {
        Group group = detail.getGroup();
        ImageLoader.get(this).load(group.getImageUrl(),
                findViewById(R.id.imgGroupInfo), R.drawable.ic_group);
        ((TextView) findViewById(R.id.tvGroupInfoName)).setText(group.getName());
        ((TextView) findViewById(R.id.tvGroupInfoType)).setText(
                Labels.groupType(this, group.getType()));
        int memberCount = detail.getMembers().size();
        ((TextView) findViewById(R.id.tvGroupInfoSummary)).setText(getString(
                R.string.group_summary,
                getResources().getQuantityString(R.plurals.group_members_count,
                        memberCount, memberCount),
                Money.format(detail.getTotalCents())));
        ((TextView) findViewById(R.id.tvGroupInfoCode)).setText(
                getString(R.string.group_invite_code, group.getInviteCode()));

        // Solo el creador puede editar el grupo.
        btnEdit.setVisibility(detail.isCreatedByMe() ? View.VISIBLE : View.GONE);

        showMembers();
    }

    /** Una fila por miembro: foto de perfil redonda, nombre y marca «Creador». */
    private void showMembers() {
        LinearLayout container = findViewById(R.id.layoutGroupMembers);
        container.removeAllViews();
        long creatorId = detail.getGroup().getCreatedBy();
        for (GroupDetail.Member member : detail.getMembers()) {
            View row = getLayoutInflater().inflate(R.layout.item_group_member, container, false);
            // El ImageLoader busca primero en memoria y disco y, si no está, la descarga en
            // segundo plano; nunca bloquea el hilo principal.
            ImageLoader.get(this).load(member.getAvatarUrl(),
                    row.findViewById(R.id.imgMemberAvatar), R.drawable.ic_person);
            ((TextView) row.findViewById(R.id.tvMemberName)).setText(member.getName());
            row.findViewById(R.id.tvMemberCreator).setVisibility(
                    member.getUserId() == creatorId ? View.VISIBLE : View.GONE);
            container.addView(row);
        }
    }

    private boolean requireOnline() {
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------- invitaciones

    /** Muestra el código, su QR (generado en el móvil con ZXing) y los botones para compartir. */
    private void showInviteDialog() {
        if (detail == null) {
            return;
        }
        Group group = detail.getGroup();
        String code = group.getInviteCode();
        View content = getLayoutInflater().inflate(R.layout.dialog_invite, null);
        ((TextView) content.findViewById(R.id.tvInviteCode)).setText(code);
        try {
            // El QR contiene el enlace, que termina en el código: sirve para las dos cosas.
            Bitmap qr = new BarcodeEncoder().encodeBitmap(InviteCodes.link(code),
                    BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX);
            ((ImageView) content.findViewById(R.id.imgInviteQr)).setImageBitmap(qr);
        } catch (WriterException e) {
            Log.e(TAG, "No se pudo generar el QR", e);
        }
        content.findViewById(R.id.btnInviteShareCode).setOnClickListener(v ->
                ShareUtils.shareText(this, getString(R.string.group_invite_text, group.getName(), code)));
        content.findViewById(R.id.btnInviteShareLink).setOnClickListener(v ->
                ShareUtils.shareText(this, getString(R.string.group_invite_text_link,
                        group.getName(), code, InviteCodes.link(code))));
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.group_invite_code, code))
                .setView(content)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    /** Comparte como texto el total del grupo y quién debe a quién (especificación 6.10). */
    private void shareSummary() {
        if (detail == null) {
            return;
        }
        StringBuilder text = new StringBuilder(getString(R.string.group_summary_share_header,
                detail.getGroup().getName(), Money.format(detail.getTotalCents())));
        if (detail.getDebts().isEmpty()) {
            text.append('\n').append(getString(R.string.group_summary_share_none));
        }
        for (GroupDetail.Debt debt : detail.getDebts()) {
            text.append('\n').append(getString(R.string.group_summary_share_debt, debt.getFromName(),
                    Money.format(debt.getTransfer().getAmountCents()), debt.getToName()));
        }
        ShareUtils.shareText(this, text.toString());
    }
}
