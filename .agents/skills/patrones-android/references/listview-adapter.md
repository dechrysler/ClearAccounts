# ListView + BaseAdapter + ViewHolder

Sesión 7. Es el requisito mínimo «custom list view con información descargada del servidor (con multimedia)»: por eso se usa `ListView` (no RecyclerView) y cada fila lleva una imagen del servidor.

## Layout de la fila (`res/layout/item_expense.xml`)

```xml
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:gravity="center_vertical"
    android:orientation="horizontal"
    android:padding="12dp">

    <ImageView
        android:id="@+id/imgExpense"
        android:layout_width="56dp"
        android:layout_height="56dp"
        android:contentDescription="@string/cd_expense_image"
        android:scaleType="centerCrop" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="wrap_content"
        android:layout_marginStart="12dp"
        android:layout_weight="1"
        android:orientation="vertical">

        <TextView
            android:id="@+id/tvConcept"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/tvSubtitle"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content" />
    </LinearLayout>

    <TextView
        android:id="@+id/tvAmount"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:textStyle="bold" />
</LinearLayout>
```

## Adapter

```java
/** Adaptador de la lista de gastos: convierte cada ExpenseRow en una fila con imagen y textos. */
public class ExpenseAdapter extends BaseAdapter {
    private final Context context;
    private final List<ExpenseRow> items;  // datos ya preparados para pintar (gasto + categoría + mi parte…)
    private final LayoutInflater inflater;

    public ExpenseAdapter(Context context, List<ExpenseRow> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
    }

    @Override
    public int getCount() { return items.size(); }

    @Override
    public ExpenseRow getItem(int position) { return items.get(position); }

    /** Devuelve el id REAL del gasto (no la posición): así al pulsar se abre el gasto correcto. */
    @Override
    public long getItemId(int position) { return items.get(position).getExpenseId(); }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            // Solo se infla cuando no hay una fila que reutilizar
            convertView = inflater.inflate(R.layout.item_expense, parent, false);
            holder = new ViewHolder();
            holder.image = convertView.findViewById(R.id.imgExpense);
            holder.concept = convertView.findViewById(R.id.tvConcept);
            holder.subtitle = convertView.findViewById(R.id.tvSubtitle);
            holder.amount = convertView.findViewById(R.id.tvAmount);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        ExpenseRow row = items.get(position);
        // Hay que asignar TODOS los campos en cada llamada: la fila puede venir reutilizada de otro gasto
        holder.concept.setText(row.getConcept());
        holder.subtitle.setText(row.getSubtitle());
        holder.amount.setText(Money.format(row.getMyAmountCents()));
        // NUNCA descargar aquí: se le pide la imagen al ImageLoader, que trabaja en segundo plano
        ImageLoader.get(context).load(row.getImagePath(), holder.image, R.drawable.ic_category_placeholder);
        return convertView;
    }

    /** Guarda las vistas de la fila para no repetir findViewById en cada scroll. */
    static class ViewHolder {
        ImageView image;
        TextView concept;
        TextView subtitle;
        TextView amount;
    }
}
```

## En el Fragment

```java
private final List<ExpenseRow> rows = new ArrayList<>();
private ExpenseAdapter adapter;

@Override
public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    super.onViewCreated(view, savedInstanceState);
    ListView listView = view.findViewById(R.id.listExpenses);
    listView.setEmptyView(view.findViewById(R.id.tvEmpty)); // texto «No hay gastos» si la lista está vacía
    adapter = new ExpenseAdapter(requireContext(), rows);
    listView.setAdapter(adapter);
    listView.setOnItemClickListener((parent, itemView, position, id) -> {
        Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
        intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, id); // id = getItemId(position)
        startActivity(intent);
    });
}

/** Al recibir datos nuevos del repositorio. */
private void showRows(List<ExpenseRow> newRows) {
    rows.clear();
    rows.addAll(newRows);
    adapter.notifyDataSetChanged();
}
```

## Deslizar para sincronizar (SwipeRefreshLayout, dependencia aprobada)

```xml
<androidx.swiperefreshlayout.widget.SwipeRefreshLayout
    android:id="@+id/swipeRefresh"
    android:layout_width="match_parent"
    android:layout_height="match_parent">

    <ListView
        android:id="@+id/listExpenses"
        android:layout_width="match_parent"
        android:layout_height="match_parent" />
</androidx.swiperefreshlayout.widget.SwipeRefreshLayout>
```

```java
swipeRefresh.setOnRefreshListener(() -> SyncRepository.getInstance(requireContext()).sync(
        new RepositoryCallback<SyncResult>() {
            @Override
            public void onSuccess(SyncResult result) {
                if (!isAdded()) return;
                swipeRefresh.setRefreshing(false);
                loadRows(); // vuelve a leer de SQLite
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                swipeRefresh.setRefreshing(false);
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
            }
        }));
```

Dependencia: `androidx.swiperefreshlayout:swiperefreshlayout:1.2.0`.
