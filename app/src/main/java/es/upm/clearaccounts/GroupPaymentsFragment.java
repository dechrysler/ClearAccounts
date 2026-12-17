package es.upm.clearaccounts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * Pestaña «Pagos» del detalle de grupo (F22): de momento solo muestra el texto vacío
 * («Aún no hay pagos registrados»). El historial de pagos del grupo llega en F25.
 */
public class GroupPaymentsFragment extends Fragment implements Refreshable {

    /** Clave del argumento con el id del grupo (lo usará F25 para consultar los pagos). */
    private static final String ARG_GROUP_ID = "groupId";

    /** Constructor vacío obligatorio: Android lo usa para recrear el fragment. */
    public GroupPaymentsFragment() {
    }

    /** Crea el fragment con el id del grupo en un Bundle de argumentos. */
    public static GroupPaymentsFragment newInstance(long groupId) {
        GroupPaymentsFragment fragment = new GroupPaymentsFragment();
        Bundle args = new Bundle();
        args.putLong(ARG_GROUP_ID, groupId);
        fragment.setArguments(args);
        return fragment;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_group_payments, container, false);
    }

    /**
     * Todavía no hay datos que recargar; F25 conectará aquí la consulta de pagos del grupo.
     * Se implementa igualmente para cumplir {@link Refreshable}.
     */
    @Override
    public void refresh() {
    }
}
