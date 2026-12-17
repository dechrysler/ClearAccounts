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
import es.upm.clearaccounts.data.repository.PersonBalance;
import es.upm.clearaccounts.domain.Money;

/**
 * Adaptador de la lista de saldos por persona (F24): foto de perfil redonda, nombre y
 * «Te debe X €» en verde, «Le debes X €» en rojo o «Estáis en paz».
 *
 * Usa el patrón ListView + BaseAdapter + ViewHolder del curso. También lo usará Inicio
 * (F26), donde cada fila muestra además el nombre del grupo (groupName).
 */
public class PersonBalanceAdapter extends BaseAdapter {

    private final Context context;
    private final List<PersonBalance> items;
    private final LayoutInflater inflater;

    /**
     * @param items lista que el llamador actualiza; tras cambiarla hay que llamar a
     *              {@link #notifyDataSetChanged()}
     */
    public PersonBalanceAdapter(Context context, List<PersonBalance> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public PersonBalance getItem(int position) {
        return items.get(position);
    }

    /** El id REAL de la persona, no la posición. */
    @Override
    public long getItemId(int position) {
        return items.get(position).getUserId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_person_balance, parent, false);
            holder = new ViewHolder();
            holder.avatar = convertView.findViewById(R.id.imgPersonAvatar);
            holder.name = convertView.findViewById(R.id.tvPersonName);
            holder.group = convertView.findViewById(R.id.tvPersonGroup);
            holder.balance = convertView.findViewById(R.id.tvPersonBalance);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        PersonBalance person = items.get(position);
        // Se asignan todos los campos siempre: la fila puede venir reutilizada de otra persona.
        holder.name.setText(person.getName());
        String groupName = person.getGroupName();
        if (groupName != null) {
            holder.group.setVisibility(View.VISIBLE);
            holder.group.setText(groupName);
        } else {
            holder.group.setVisibility(View.GONE);
        }
        long amount = person.getAmountCents();
        if (amount > 0) {
            holder.balance.setText(context.getString(R.string.person_balance_positive,
                    Money.format(amount)));
            holder.balance.setTextColor(ContextCompat.getColor(context, R.color.login_primary));
        } else if (amount < 0) {
            holder.balance.setText(context.getString(R.string.person_balance_negative,
                    Money.format(-amount)));
            holder.balance.setTextColor(ContextCompat.getColor(context, R.color.danger));
        } else {
            holder.balance.setText(R.string.person_balance_zero);
            holder.balance.setTextColor(ContextCompat.getColor(context, R.color.text_body));
        }
        // El ImageLoader busca en memoria/disco y descarga en segundo plano: no bloquea la UI.
        ImageLoader.get(context).load(person.getAvatarUrl(), holder.avatar, R.drawable.ic_person);
        return convertView;
    }

    /** Vistas de una fila, guardadas para no repetir findViewById en cada scroll. */
    static class ViewHolder {
        ImageView avatar;
        TextView name;
        TextView group;
        TextView balance;
    }
}
