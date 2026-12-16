package es.upm.clearaccounts.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.repository.ExpenseRow;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Adaptador de la lista de gastos (custom ListView, sesión 7 del curso).
 *
 * Convierte cada {@link ExpenseRow} en una fila con imagen, textos e importe. Usa el patrón
 * ViewHolder: las vistas de cada fila se buscan con findViewById solo la primera vez y se
 * reutilizan al hacer scroll (Android recicla las filas que salen de la pantalla).
 */
public class ExpenseAdapter extends BaseAdapter {

    private final Context context;
    private final List<ExpenseRow> rows;
    private final LayoutInflater inflater;

    /**
     * @param rows lista que el Fragment rellena; tras cambiarla hay que llamar a
     *             {@link #notifyDataSetChanged()}
     */
    public ExpenseAdapter(Context context, List<ExpenseRow> rows) {
        this.context = context;
        this.rows = rows;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public ExpenseRow getItem(int position) {
        return rows.get(position);
    }

    /** El id REAL del gasto (no la posición): así al pulsar se abre el gasto correcto. */
    @Override
    public long getItemId(int position) {
        return rows.get(position).getExpenseId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            // Solo inflamos cuando Android no nos da una fila vieja para reutilizar.
            convertView = inflater.inflate(R.layout.item_expense, parent, false);
            holder = new ViewHolder();
            holder.image = convertView.findViewById(R.id.imgExpense);
            holder.concept = convertView.findViewById(R.id.tvExpenseConcept);
            holder.subtitle = convertView.findViewById(R.id.tvExpenseSubtitle);
            holder.amount = convertView.findViewById(R.id.tvExpenseAmount);
            holder.total = convertView.findViewById(R.id.tvExpenseTotal);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        ExpenseRow row = rows.get(position);
        // Se asignan TODOS los campos siempre: la fila puede venir reutilizada de otro gasto.
        holder.concept.setText(row.getConcept());
        holder.subtitle.setText(context.getString(R.string.expense_row_subtitle,
                DateUtils.formatShort(row.getDate()), row.getSubtitle()));
        holder.amount.setText(Money.format(row.getMyAmountCents()));
        if (row.isShared()) {
            holder.total.setVisibility(View.VISIBLE);
            holder.total.setText(context.getString(R.string.expense_row_of_total,
                    Money.format(row.getTotalCents())));
        } else {
            holder.total.setVisibility(View.GONE);
        }
        // NUNCA se descarga aquí (hilo principal): el ImageLoader lo hace en segundo plano
        // y pinta la imagen solo si la fila sigue mostrando este gasto.
        ImageLoader.get(context).load(row.getImagePath(), holder.image, R.drawable.ic_receipt);
        return convertView;
    }

    /** Vistas de una fila, guardadas para no repetir findViewById en cada scroll. */
    static class ViewHolder {
        ImageView image;
        TextView concept;
        TextView subtitle;
        TextView amount;
        TextView total;
    }
}
