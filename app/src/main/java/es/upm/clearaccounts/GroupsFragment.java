package es.upm.clearaccounts;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import android.content.Intent;
import com.google.android.material.button.MaterialButton;
public class GroupsFragment extends Fragment {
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

        // Buscamos el botón dentro del diseño de este Fragment.
        MaterialButton btnOpenGroupDetail =
                view.findViewById(R.id.btnOpenGroupDetail);

        btnOpenGroupDetail.setOnClickListener(v -> {
            // Abrimos el detalle y conservamos MainActivity para volver con Atrás.
            Intent intent = new Intent(
                    requireContext(), GroupDetailActivity.class);
            startActivity(intent);
        });
        // Localizamos el acceso provisional al formulario de grupos.
        MaterialButton btnOpenGroupForm =
                view.findViewById(R.id.btnOpenGroupForm);

        btnOpenGroupForm.setOnClickListener(v -> {
            // Conservamos MainActivity para regresar a Grupos con Atrás.
            Intent intent = new Intent(
                    requireContext(), GroupFormActivity.class);
            startActivity(intent);
        });
    }
}
