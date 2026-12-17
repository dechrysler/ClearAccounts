package es.upm.clearaccounts.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.repository.SettlementRow;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Adaptador del historial de pagos de un grupo (F25): icono de pago, «Ana → Pablo»,
 * «fecha · nota» (o solo la fecha si no hay nota) y el importe.
 *
 * Mismo patrón ListView + BaseAdapter + ViewHolder que el resto de listas del curso. La
 * pulsación (y la pulsación larga para borrar) las gestiona la pantalla que lo usa, no el
 * adaptador. También lo usará Inicio (F26), donde cada fila muestra además el nombre del
 * grupo.
 */
public class SettlementAdapter extends BaseAdapter {

    private final Context context;
    private final List<SettlementRow> items;
    private final LayoutInflater inflater;

    /**
     * @param items lista que el llamador actualiza; tras cambiarla hay que llamar a
     *              {@link #notifyDataSetChanged()}
     */
    public SettlementAdapter(Context context, List<SettlementRow> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public SettlementRow getItem(int position) {
        return items.get(position);
    }

    /** El id REAL del pago, no la posición (se usa para borrarlo). */
    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_settlement, parent, false);
            holder = new ViewHolder();
            holder.title = convertView.findViewById(R.id.tvSettlementTitle);
            holder.subtitle = convertView.findViewById(R.id.tvSettlementSubtitle);
            holder.amount = convertView.findViewById(R.id.tvSettlementAmount);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        SettlementRow row = items.get(position);
        // Se asignan todos los campos siempre: la fila puede venir reutilizada de otro pago.
        holder.title.setText(context.getString(R.string.settlement_row_title,
                row.getFromName(), row.getToName()));
        holder.subtitle.setText(subtitleOf(row));
        holder.amount.setText(Money.format(row.getAmountCents()));
        return convertView;
    }

    /**
     * Texto de apoyo de la fila: «fecha · nota». Si el pago no tiene nota se queda solo la
     * fecha, y si la fila trae el nombre del grupo (Inicio) se añade al final.
     */
    private String subtitleOf(SettlementRow row) {
        String subtitle = DateUtils.formatShort(row.getDate());
        String note = row.getNote();
        if (note != null && !note.isEmpty()) {
            // Misma plantilla «%1$s · %2$s» que usan las filas de gastos.
            subtitle = context.getString(R.string.expense_row_subtitle, subtitle, note);
        }
        String groupName = row.getGroupName();
        if (groupName != null) {
            subtitle = context.getString(R.string.expense_row_subtitle, subtitle, groupName);
        }
        return subtitle;
    }

    /** Vistas de una fila, guardadas para no repetir findViewById en cada scroll. */
    static class ViewHolder {
        TextView title;
        TextView subtitle;
        TextView amount;
    }
}
