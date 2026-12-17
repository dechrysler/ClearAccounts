package es.upm.clearaccounts.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.List;

import es.upm.clearaccounts.R;
import es.upm.clearaccounts.data.image.ImageLoader;
import es.upm.clearaccounts.data.repository.PairHistory;
import es.upm.clearaccounts.domain.Money;
import es.upm.clearaccounts.util.DateUtils;

/**
 * Adaptador del historial entre dos personas (F24): imagen del gasto o icono de pago,
 * título, «fecha · subtítulo» e importe con el signo con que cuenta en el saldo (verde si
 * suma, rojo si resta).
 *
 * Mismo patrón ListView + BaseAdapter + ViewHolder que {@link ExpenseAdapter}.
 */
public class PairHistoryAdapter extends BaseAdapter {

    private final Context context;
    private final List<PairHistory.Item> items;
    private final LayoutInflater inflater;

    /**
     * @param items lista que la Activity actualiza; tras cambiarla hay que llamar a
     *              {@link #notifyDataSetChanged()}
     */
    public PairHistoryAdapter(Context context, List<PairHistory.Item> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public PairHistory.Item getItem(int position) {
        return items.get(position);
    }

    /** El id REAL del gasto o del pago, no la posición. */
    @Override
    public long getItemId(int position) {
        return items.get(position).getId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_pair_history, parent, false);
            holder = new ViewHolder();
            holder.image = convertView.findViewById(R.id.imgPairItem);
            holder.title = convertView.findViewById(R.id.tvPairTitle);
            holder.subtitle = convertView.findViewById(R.id.tvPairSubtitle);
            holder.amount = convertView.findViewById(R.id.tvPairAmount);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        PairHistory.Item item = items.get(position);
        // Se asignan todos los campos siempre: la fila puede venir reutilizada de otro movimiento.
        holder.title.setText(item.getTitle());
        String date = DateUtils.formatShort(item.getDate());
        String subtitle = item.getSubtitle();
        if (subtitle != null && !subtitle.isEmpty()) {
            holder.subtitle.setText(context.getString(R.string.expense_row_subtitle, date, subtitle));
        } else {
            holder.subtitle.setText(date);
        }
        long amount = item.getAmountCents();
        if (amount > 0) {
            holder.amount.setText(context.getString(R.string.pair_amount_positive,
                    Money.format(amount)));
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.login_primary));
        } else if (amount < 0) {
            holder.amount.setText(context.getString(R.string.pair_amount_negative,
                    Money.format(-amount)));
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.danger));
        } else {
            holder.amount.setText(Money.format(0));
            holder.amount.setTextColor(ContextCompat.getColor(context, R.color.text_body));
        }
        int placeholder = item.getType() == PairHistory.Type.EXPENSE
                ? R.drawable.ic_receipt : R.drawable.ic_payment;
        // El ImageLoader descarga en segundo plano; nunca se descarga aquí en el hilo principal.
        ImageLoader.get(context).load(item.getImagePath(), holder.image, placeholder);
        return convertView;
    }

    /** Vistas de una fila, guardadas para no repetir findViewById en cada scroll. */
    static class ViewHolder {
        ImageView image;
        TextView title;
        TextView subtitle;
        TextView amount;
    }
}
