package es.upm.clearaccounts;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import es.upm.clearaccounts.data.model.Group;
import es.upm.clearaccounts.data.repository.GroupRepository;
import es.upm.clearaccounts.data.repository.RepositoryCallback;
import es.upm.clearaccounts.session.SessionManager;
import es.upm.clearaccounts.util.InviteCodes;
import es.upm.clearaccounts.util.NetworkUtils;

/**
 * Abre un enlace de invitación clearaccounts://join/123456 (F19).
 *
 * Android la lanza gracias al intent-filter del manifest (acción VIEW + categoría
 * BROWSABLE + esquema propio): al pulsar el enlace en el navegador o en otra app, el
 * sistema sabe que lo abre ClearAccounts. No tiene interfaz: se une al grupo y abre su
 * detalle.
 *
 * Limitación conocida: WhatsApp solo convierte en pulsables los enlaces https://; con el
 * backend desplegado con dominio propio se podría pasar a un App Link https.
 */
public class JoinLinkActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Uri data = getIntent().getData();
        String code = InviteCodes.extract(data != null ? data.toString() : null);

        if (code == null) {
            Toast.makeText(this, R.string.scan_qr_invalid, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        if (!SessionManager.getInstance().isLoggedIn()) {
            // Sin sesión no podemos unirnos: primero hay que iniciar sesión.
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        if (!NetworkUtils.isOnline(this)) {
            Toast.makeText(this, R.string.needs_connection, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        GroupRepository.getInstance(this).join(code, new RepositoryCallback<Group>() {
            @Override
            public void onSuccess(Group group) {
                Toast.makeText(JoinLinkActivity.this, getString(R.string.join_done, group.getName()),
                        Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(JoinLinkActivity.this, GroupDetailActivity.class);
                intent.putExtra(GroupDetailActivity.EXTRA_GROUP_ID, group.getId());
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(JoinLinkActivity.this, message, Toast.LENGTH_LONG).show();
                finish();
            }
        });
    }
}
