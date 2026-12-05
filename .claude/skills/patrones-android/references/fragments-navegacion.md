# Fragments y barra inferior

Página «Fragments paso a paso» del curso (`FragmentContainerView` + `replace`). Requisito opcional «uso de fragments» (1 punto). La barra inferior es `BottomNavigationView` de Material Components (ya está en las dependencias).

## Layout de MainActivity

```xml
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:id="@+id/main"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:orientation="vertical">

    <androidx.fragment.app.FragmentContainerView
        android:id="@+id/fragmentContainer"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1" />

    <com.google.android.material.bottomnavigation.BottomNavigationView
        android:id="@+id/bottomNav"
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        app:menu="@menu/bottom_nav" />
</LinearLayout>
```

`res/menu/bottom_nav.xml`:

```xml
<menu xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:id="@+id/nav_home" android:icon="@drawable/ic_home" android:title="@string/nav_home" />
    <item android:id="@+id/nav_expenses" android:icon="@drawable/ic_expenses" android:title="@string/nav_expenses" />
    <item android:id="@+id/nav_groups" android:icon="@drawable/ic_groups" android:title="@string/nav_groups" />
    <item android:id="@+id/nav_profile" android:icon="@drawable/ic_profile" android:title="@string/nav_profile" />
</menu>
```

Los iconos se crean en Android Studio con *New → Vector Asset* (Material Icons).

## MainActivity

```java
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            // Los ids de R no son constantes: if / else if en vez de switch
            int id = item.getItemId();
            Fragment fragment;
            if (id == R.id.nav_home) fragment = new HomeFragment();
            else if (id == R.id.nav_expenses) fragment = new ExpensesFragment();
            else if (id == R.id.nav_groups) fragment = new GroupsFragment();
            else fragment = new ProfileFragment();
            showFragment(fragment);
            return true; // marca la pestaña como seleccionada
        });

        // Solo la primera vez: al girar la pantalla, Android restaura el fragment que había
        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_home);
        }
    }

    /** Sustituye el fragment visible por otro (patrón del curso). */
    private void showFragment(Fragment fragment) {
        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(R.id.fragmentContainer, fragment)
                .commit();
    }
}
```

Con `replace` cada pestaña se crea de nuevo al volver a ella, así que sus datos se recargan desde SQLite (es rápido). Si se quiere conservar el estado, la alternativa es añadir los 4 fragments una vez y alternar con `show()` / `hide()`; se decide en F01.

**Márgenes del sistema:** el template aplica los insets de las barras del sistema al layout raíz (`ViewCompat.setOnApplyWindowInsetsListener`). `BottomNavigationView` ya aplica el margen inferior por su cuenta; si aparece un hueco doble abajo, aplica en el raíz solo el margen superior.

## Fragment

```java
public class ExpensesFragment extends Fragment {

    /** Constructor vacío obligatorio: Android lo usa para recrear el fragment. */
    public ExpensesFragment() { }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        // Aquí solo se infla el layout
        return inflater.inflate(R.layout.fragment_expenses, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // Aquí se buscan las vistas y se ponen los listeners; requireContext() para el contexto
    }
}
```

Fragment con parámetros (patrón `newInstance` del curso):

```java
public static GroupExpensesFragment newInstance(long groupId) {
    GroupExpensesFragment fragment = new GroupExpensesFragment();
    Bundle args = new Bundle();
    args.putLong(ARG_GROUP_ID, groupId);
    fragment.setArguments(args); // sobrevive a la recreación del fragment
    return fragment;
}
```

## Abrir otra Activity con datos

```java
// En la Activity de destino
public static final String EXTRA_EXPENSE_ID = "es.upm.clearaccounts.EXTRA_EXPENSE_ID";

// Desde el origen
Intent intent = new Intent(requireContext(), ExpenseDetailActivity.class);
intent.putExtra(ExpenseDetailActivity.EXTRA_EXPENSE_ID, expenseId);
startActivity(intent);

// En onCreate del destino
long expenseId = getIntent().getLongExtra(EXTRA_EXPENSE_ID, -1);
if (expenseId == -1) { finish(); return; } // llegó sin id: no hay nada que mostrar
```
