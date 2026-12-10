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

public class ExpensesFragment extends Fragment {
    public ExpensesFragment(){

    }
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState){
    return inflater.inflate(R.layout.fragment_expenses, container, false);
    }
    @Override
    public void onViewCreated(@NonNull View view,
                              @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Buscamos el botón dentro del diseño de este Fragment.
        MaterialButton btnOpenExpenseDetail =
                view.findViewById(R.id.btnOpenExpenseDetail);

        btnOpenExpenseDetail.setOnClickListener(v -> {
            // El Fragment obtiene el contexto de la Activity que lo contiene.
            Intent intent = new Intent(
                    requireContext(), ExpenseDetailActivity.class);
            startActivity(intent);
        });
        // Localizamos el acceso provisional al formulario de gastos.
        MaterialButton btnOpenExpenseForm =
                view.findViewById(R.id.btnOpenExpenseForm);

        btnOpenExpenseForm.setOnClickListener(v -> {
            // Abrimos el formulario y conservamos MainActivity para volver con Atrás.
            Intent intent = new Intent(
                    requireContext(), ExpenseFormActivity.class);
            startActivity(intent);
        });
    }
}
