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
import es.upm.clearaccounts.data.repository.GroupRow;
import es.upm.clearaccounts.domain.Money;

/**
 * Adaptador de la lista de grupos (custom ListView con la imagen del grupo descargada del
 * servidor). Mismo patrón ViewHolder que {@link ExpenseAdapter}.
 */
public class GroupAdapter extends BaseAdapter {

    private final Context context;
    private final List<GroupRow> rows;
    private final LayoutInflater inflater;

    public GroupAdapter(Context context, List<GroupRow> rows) {
        this.context = context;
        this.rows = rows;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() {
        return rows.size();
    }

    @Override
    public GroupRow getItem(int position) {
        return rows.get(position);
    }

    /** El id real del grupo, para abrir su detalle. */
    @Override
    public long getItemId(int position) {
        return rows.get(position).getGroupId();
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_group, parent, false);
            holder = new ViewHolder();
            holder.image = convertView.findViewById(R.id.imgGroup);
            holder.name = convertView.findViewById(R.id.tvGroupName);
            holder.members = convertView.findViewById(R.id.tvGroupMembers);
            holder.balance = convertView.findViewById(R.id.tvGroupBalance);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        GroupRow row = rows.get(position);
        holder.name.setText(row.getName());
        holder.members.setText(context.getResources().getQuantityString(
                R.plurals.group_members_count, row.getMemberCount(), row.getMemberCount()));
        bindBalance(context, holder.balance, row.getMyBalanceCents());
        ImageLoader.get(context).load(row.getImageUrl(), holder.image, R.drawable.ic_group);
        return convertView;
    }

    /** «Te deben X» en verde, «Debes X» en rojo o «Estás al día». */
    public static void bindBalance(Context context, TextView view, long balanceCents) {
        if (balanceCents > 0) {
            view.setText(context.getString(R.string.group_balance_positive, Money.format(balanceCents)));
            view.setTextColor(ContextCompat.getColor(context, R.color.login_primary));
        } else if (balanceCents < 0) {
            view.setText(context.getString(R.string.group_balance_negative, Money.format(-balanceCents)));
            view.setTextColor(ContextCompat.getColor(context, R.color.danger));
        } else {
            view.setText(R.string.group_balance_zero);
            view.setTextColor(ContextCompat.getColor(context, R.color.login_secondary));
        }
    }

    static class ViewHolder {
        ImageView image;
        TextView name;
        TextView members;
        TextView balance;
    }
}
