# Encargo F22–F26: pantalla de grupo con pestañas, saldos por persona, historial de pagos e Inicio

> **Para el agente que programe (y para quien lo revise).** Fecha: **17/12/2026**. Lo ha
> decidido Marcos y lo ha documentado Opus; lo programa DeepSeek **una tarea cada vez y en
> este orden: F22 → F24 → F25 → F23 → F26**. Cada tarea es una petición aparte: no
> adelantes la siguiente. Reglas generales en [`AGENTS.md`](../../AGENTS.md); qué hace la app
> en [especificación §4.4, §4.10, §6.5 y §6.6](../especificacion-funcional.md); patrones en la
> skill `patrones-android`.

## 0. Contexto y decisiones (no se discuten en la implementación)

**Problema.** Hoy `GroupDetailActivity` es un único `ListView` con una cabecera (resumen,
deudas simplificadas y 5 botones) y los gastos del grupo sin filtros. Para saber lo que debes
a cada persona hay que esperar a que salga una deuda simplificada o abrir gasto por gasto, y
los pagos (liquidaciones) registrados no se ven en ninguna parte.

**Decisiones de Marcos (17/12/2026):**

1. El detalle de grupo pasa a tener **tres pestañas: Gastos · Saldos · Pagos** y un **icono
   «i» en la barra** que abre una pantalla nueva de **información del grupo** (miembros,
   código, invitar, compartir resumen y **Editar**, que sale del detalle).
2. **Saldo con cada persona = deuda directa entre ella y tú** (regla nueva de la
   especificación §6.5 «Saldo entre dos personas»). Los «pagos sugeridos» (deudas
   simplificadas de todo el grupo) se mantienen arriba en la pestaña Saldos.
3. Al pulsar una persona se abre el **historial entre los dos**: pagos **y** los gastos que
   crearon la deuda, por fecha, con un botón «Registrar pago» ya relleno.
4. **Borrar un pago** propio con pulsación larga (solo quien lo registró, con conexión y
   confirmación). Cierra lo que tenía pendiente F13.
5. En **Inicio**, además del total: deudas **por persona y grupo** («Ana te debe 20 € · Viaje
   a Sevilla») y los **últimos pagos** en los que participas.
6. **Sin cambios en el backend ni en la API** (todo llega ya por `GET /api/sync`) y **sin
   cambios de esquema en SQLite** (`DATABASE_VERSION` sigue en 1). Solo consultas nuevas en
   los DAOs.
7. La interfaz se puede dejar sencilla: Marcos la pulirá en otra iteración. Lo que importa es
   que funcione, se entienda y siga los patrones del curso.

**Límites para todas las tareas:**

- Solo Java + XML. **Sin dependencias nuevas**: `TabLayout`, `MaterialToolbar` y los
  `Chip` ya vienen con Material Components (`com.google.android.material`, ya aprobado).
  **Nada de `ViewPager2`**: las pestañas cambian el fragment con
  `getSupportFragmentManager().beginTransaction().replace(...)`, el patrón del curso.
- Listas con `ListView` + `BaseAdapter` + `ViewHolder` (nada de `RecyclerView`).
- Lecturas desde SQLite a través de los repositorios; SQL solo en los DAOs; nunca red ni BD
  en el hilo principal (`AppExecutors`). En Fragments `if (!isAdded()) return;` y en
  Activities `if (isFinishing() || isDestroyed()) return;` al recibir el callback.
- Dinero en céntimos (`long`) con `Money`. Textos en `res/values/strings.xml` bajo un
  comentario con el ID (`<!-- F22 -->`…). Colores: `on_primary` sobre el verde y nunca
  `@color/white` como color de texto (ver la [nota para chrysler](cambios-de-marcos-para-chrysler.md) §3, punto 4).
- Escrituras (registrar o borrar pago) solo con conexión: `NetworkUtils.isOnline` y el texto
  `needs_connection`, como ya hace `GroupDetailActivity.requireOnline()`.
- No toques `backend/`, `ApiService` (ya tiene `deleteSettlement`), `ClearAccountsContract`
  ni `ClearAccountsDbHelper`.
- Javadoc en español en cada clase y método público explicando qué hace y **por qué**.
- Al terminar cada tarea: `.\gradlew.bat assembleDebug testDebugUnitTest` en verde (en el PC
  de Marcos con `"-Porg.gradle.java.installations.auto-detect=false"
  "-Porg.gradle.java.installations.paths=$env:JAVA_HOME"`) y la respuesta con el formato de
  `AGENTS.md` §7. **No hagas commit**: lo revisa y lo commitea Marcos (o Opus).

## 1. Clases compartidas que se crean por el camino

| Clase (paquete) | La crea | Para qué |
|---|---|---|
| `data/repository/PersonBalance` | F24 | Saldo directo con una persona: `groupId`, `groupName` (null dentro de un grupo), `userId`, `name`, `avatarUrl` (nullable), `amountCents` (positivo = te debe; negativo = le debes; 0 = en paz) |
| `data/repository/PairHistory` | F24 | Lo que muestra el historial entre dos: nombre del otro, saldo con él y `List<PairHistory.Item>` |
| `data/repository/SettlementRow` | F25 | Fila de un pago ya con nombres: `id`, `groupId`, `groupName` (nullable), `fromUserId`, `fromName`, `toUserId`, `toName`, `amountCents`, `date`, `note`, `createdByMe` |
| `SettlementDialogs` (paquete raíz) | F24 | El diálogo «Registrar pago» que hoy está dentro de `GroupDetailActivity`, sacado a un método estático reutilizable |
| `adapter/PersonBalanceAdapter` + `item_person_balance.xml` | F24 | Filas de saldo por persona (también en Inicio) |
| `adapter/SettlementAdapter` + `item_settlement.xml` | F25 | Filas de pago (también en Inicio) |

## 2. F22 — Detalle de grupo con pestañas e información del grupo

**Dónde:** `GroupDetailActivity`, `res/layout/activity_group_detail.xml`,
`header_group_detail.xml`, nuevos `GroupExpensesFragment`, `GroupBalancesFragment`,
`GroupPaymentsFragment`, `GroupInfoActivity`, `res/layout/activity_group_info.xml`,
`fragment_group_expenses.xml`, `fragment_group_balances.xml`, `fragment_group_payments.xml`,
`res/menu/menu_group_detail.xml`, `res/drawable/ic_info.xml`, `AndroidManifest.xml`,
`strings.xml`, `GroupDetail.Member` (añadir `avatarUrl`).

**Qué:**

1. `activity_group_detail.xml` (de arriba abajo, `LinearLayout` vertical dentro del
   `FrameLayout` `@id/main` que ya ajusta los *insets*):
   - `MaterialToolbar` `@id/toolbarGroupDetail`: título = nombre del grupo, flecha atrás
     (`setNavigationOnClickListener(v -> finish())`) y el menú `menu_group_detail.xml` con
     un único elemento `@id/actionGroupInfo` (icono `ic_info`, `showAsAction="always"`,
     título `group_info_title`). Como el tema es `NoActionBar`, el menú se infla con
     `toolbar.inflateMenu(...)` y `setOnMenuItemClickListener`, sin `setSupportActionBar`.
   - Cabecera compacta (`header_group_detail.xml`, reducida): imagen, «N miembros · X € en
     total», **mi saldo** (`GroupAdapter.bindBalance`) y los botones **Añadir gasto** y
     **Registrar pago**. Salen de aquí la lista de deudas, Invitar, Compartir resumen y
     Editar.
   - `TabLayout` `@id/tabsGroupDetail` con tres pestañas: `group_tab_expenses` («Gastos»),
     `group_tab_balances` («Saldos»), `group_tab_payments` («Pagos»).
   - `FragmentContainerView` `@id/groupTabContainer` que ocupa el resto (`layout_weight=1`).
2. `GroupDetailActivity`:
   - Al cambiar de pestaña (`TabLayout.OnTabSelectedListener`) hace `replace` del fragment
     correspondiente en `groupTabContainer`. Cada fragment se crea con
     `newInstance(groupId)` (argumento en un `Bundle`).
   - Guarda la pestaña elegida en `onSaveInstanceState` y la restaura (al girar la pantalla
     el `FragmentManager` ya recrea el fragment: **no** hagas un `replace` nuevo si
     `savedInstanceState != null`).
   - Acepta un extra opcional `EXTRA_TAB` (0 Gastos, 1 Saldos, 2 Pagos) para abrir
     directamente una pestaña (lo usa F26).
   - En `onResume` recarga la cabecera y llama a `refresh()` del fragment visible si
     implementa `Refreshable` (la interfaz que ya existe). Tras registrar un pago, igual.
   - Se queda con: cargar `GroupDetail`, la cabecera y el diálogo de registrar pago (hasta
     que F24 lo saque a `SettlementDialogs`).
3. `GroupExpensesFragment` (implementa `Refreshable`): la lista de gastos del grupo que hoy
   está en la Activity (mismo `ExpenseAdapter`, mismo texto vacío, pulsar → 
   `ExpenseDetailActivity`). Los datos los saca de `GroupRepository.getDetail(groupId)`
   (`getExpenses()`). F23 le añade filtros.
4. `GroupBalancesFragment` (implementa `Refreshable`): de momento muestra la sección
   **Pagos sugeridos** (`group_suggested_title`): las deudas simplificadas de
   `GroupDetail.getDebts()`, con el mismo comportamiento que hoy (pulsar una en la que
   participo abre el diálogo de pago relleno; el fragment se lo pide a la Activity con un
   método público `showSettlementDialog(Transfer)` a través de `requireActivity()`). F24 le
   añade la lista por persona.
5. `GroupPaymentsFragment` (implementa `Refreshable`): de momento solo el texto vacío
   `group_payments_empty` («Aún no hay pagos registrados»). F25 lo rellena.
6. `GroupInfoActivity` (nueva, `exported="false"`, extra `EXTRA_GROUP_ID`), con
   `activity_group_info.xml` en un `ScrollView`:
   - `MaterialToolbar` con flecha atrás y título `group_info_title` («Información del grupo»).
   - Imagen, nombre, tipo (`Labels`), «N miembros · X € en total».
   - **Miembros** (lo pidió Marcos: **que se vea la foto de cada uno**): una fila por
     miembro con su **foto de perfil** redonda (`ShapeableImageView` con
     `ShapeAppearance.ClearAccounts.Circle`, 40 dp) cargada con
     `ImageLoader.get(ctx).load(avatarUrl, imageView, R.drawable.ic_person)` (si no tiene
     foto queda `ic_person`; `SyncRepository` ya hace `prefetch` de los avatares, así que
     se ven sin conexión), nombre, «Tú» para mí y la marca `group_info_creator`
     («Creador») en el creador. Son pocas filas: van en un
     `LinearLayout` (no hace falta `ListView`). `GroupDetail.Member` gana un campo
     `@Nullable avatarUrl`, que rellena `GroupRepository.membersOf`.
   - **Código de invitación** y botones **Invitar** (el diálogo con QR que hoy está en
     `GroupDetailActivity.showInviteDialog`, se mueve aquí sin cambios),
     **Compartir resumen** (se mueve `shareSummary`) y **Editar grupo** (solo si
     `detail.isCreatedByMe()`, con conexión, abre `GroupFormActivity`).
   - En `onResume` recarga (por si se editó el grupo).
7. `ic_info.xml`: vector de 24 dp (círculo con «i») en el mismo estilo que los `ic_*`
   que ya hay.

**Verificación:** compila; abrir un grupo muestra la barra con el nombre, la cabecera y las
tres pestañas; Gastos lista lo mismo que antes; Saldos muestra los pagos sugeridos y
pulsarlos abre el diálogo; el icono «i» abre la información con los miembros; Invitar,
Compartir resumen y Editar (solo el creador) funcionan desde ahí; girar la pantalla conserva
la pestaña.

## 3. F24 — Saldos por persona e historial entre dos

**Dónde:** `domain/BalanceCalculator` (+ `BalanceCalculatorTest`),
`data/local/dao/SettlementDao` y `SQLiteSettlementDao`, `GroupRepository`,
nuevos `PersonBalance`, `PairHistory`, `SettlementDialogs`, `PairHistoryActivity`,
`adapter/PersonBalanceAdapter`, `adapter/PairHistoryAdapter`,
`res/layout/item_person_balance.xml`, `item_pair_history.xml`,
`activity_pair_history.xml`, `GroupBalancesFragment`, `fragment_group_balances.xml`,
`GroupDetailActivity`, `AndroidManifest.xml`, `strings.xml`.

**Qué:**

1. **Cálculo (Java puro, con tests).** Nuevo método en `BalanceCalculator`:

   ```java
   /** Saldo directo entre `me` y cada otro miembro (especificación 6.5, «Saldo entre dos personas»). */
   public static Map<Long, Long> pairwise(long me, Collection<Long> memberIds,
           List<ExpenseData> expenses, List<SettlementData> settlements)
   ```

   Devuelve, ordenado por id (`TreeMap`), **una entrada por cada miembro distinto de `me`**
   (aunque sea 0). Para cada otro `x`:
   - gasto que pagué yo (`payerId == me`): `+ parte de x` (si x participa);
   - gasto que pagó x (`payerId == x`): `− mi parte` (si yo participo);
   - pago mío a x (`from == me, to == x`): `+ importe`;
   - pago de x a mí (`from == x, to == me`): `− importe`.

   Positivo = x me debe; negativo = le debo a x. Los gastos que pagó un tercero no cuentan
   entre `me` y `x`. **Propiedad**: la suma de todos los valores es igual a
   `balances(...).get(me)`.

   **Tests JUnit** nuevos en `BalanceCalculatorTest` (mismos datos que el ejemplo de la
   especificación 6.5: A=1, B=2, C=3; A paga 90 € entre A, B y C; B paga 30 € entre B y C):
   - desde A: B → +3000, C → +3000;
   - desde B: A → −3000, C → +1500;
   - desde C: A → −3000, B → −1500;
   - un pago de C a A de 30 € deja a C en 0 desde A (y A en 0 desde C);
   - un miembro sin gastos en común aparece con 0;
   - el pagador que no participa (regalo) suma la parte entera del otro;
   - para cada usuario, la suma de `pairwise` es igual a su `balances`.
2. **DAO.** `SettlementDao.getBetween(long groupId, long userA, long userB)` (y su
   implementación): pagos del grupo entre esos dos en cualquier sentido, por
   `date DESC, _id DESC`, con selección y argumentos (`group_id = ? AND ((from_user_id = ?
   AND to_user_id = ?) OR (from_user_id = ? AND to_user_id = ?))`).
3. **Repositorio** (`GroupRepository`, lectura en el executor y resultado en el hilo
   principal):
   - `getPersonBalances(long groupId, RepositoryCallback<List<PersonBalance>>)`: uno por
     miembro distinto de mí, con su nombre y avatar, usando `BalanceCalculator.pairwise`.
     Reutiliza la preparación de datos del método privado `balances(...)` (sácala a un
     método privado común para no repetirla). Orden: primero quien más te debe, después en
     paz, al final a quien más debes (por `amountCents` descendente).
   - `getPairHistory(long groupId, long otherUserId, RepositoryCallback<PairHistory>)`:
     saldo con esa persona y, ordenados por fecha descendente (y `createdAt` si empatan):
     - **gastos** del grupo pagados por mí en los que el otro tiene parte, o pagados por el
       otro en los que yo tengo parte. Importe que se muestra: la parte que genera la deuda,
       con signo (+ si te la deben, − si la debes). Título = concepto; subtítulo «Pagó Ana ·
       tu parte 15,00 €» o «Pagaste tú · su parte 15,00 €»;
     - **pagos** de `getBetween`, con el signo con que cuentan en `pairwise` (pago mío al
       otro: +, reduce lo que debo; pago del otro a mí: −, reduce lo que me debe) y la nota
       si la hay. Título «Le pagaste» / «Te pagó»; subtítulo, la nota.

     **Todos los importes llevan el signo con que cuentan en el saldo, así que la suma de
     la lista es igual al saldo con esa persona** (añade un test de esto si sacas la
     construcción de la lista a un método testeable; si no, compruébalo a mano).

     `PairHistory.Item` lleva: `type` (`EXPENSE` o `SETTLEMENT`), `id`, `date`, `title`,
     `subtitle`, `amountCents` (con signo), `createdByMe` (para borrar en F25) e
     `imagePath` (ticket o icono de categoría en los gastos; null en los pagos).
4. **`SettlementDialogs.show(AppCompatActivity activity, long groupId,
   List<GroupDetail.Member> members, @Nullable BalanceCalculator.Transfer suggested,
   Runnable onSaved)`**: mueve aquí el código de `GroupDetailActivity.showSettlementDialog`
   sin cambiar su comportamiento (validaciones de la regla 6.6 incluidas).
   `GroupDetailActivity` y `PairHistoryActivity` lo usan.
5. **`GroupBalancesFragment`**: el bloque «Pagos sugeridos» de F22 va como cabecera
   (`addHeaderView`) de un `ListView` con `PersonBalanceAdapter`. Encima de la lista, un
   `Spinner` de filtro (`group_balance_filter_*`): **Todos · Te deben · Debes · En paz**
   (filtra en memoria la lista ya cargada). Fila (`item_person_balance.xml`): **foto de perfil** redonda como en la lista de miembros de F22,
   nombre y «Te debe 20,00 €» en verde / «Le debes 5,00 €» en rojo (`danger`) / «Estáis en
   paz» en el color normal. Pulsar → `PairHistoryActivity`.
6. **`PairHistoryActivity`** (nueva, `exported="false"`, extras `EXTRA_GROUP_ID` y
   `EXTRA_USER_ID`): `MaterialToolbar` con «Tú y Ana» (`pair_title`) y flecha atrás;
   cabecera con el saldo en grande y el botón **Registrar pago** (con conexión) que abre
   `SettlementDialogs` relleno: si le debo, de mí a él por `|saldo|`; si me debe, de él a
   mí; si es 0, sin importe. Debajo, `ListView` con `PairHistoryAdapter`
   (`item_pair_history.xml`: imagen o icono de pago, título, «fecha · subtítulo» e importe
   con signo y color). Pulsar un gasto → `ExpenseDetailActivity`. Texto vacío
   `pair_history_empty` («No tenéis gastos ni pagos en común»). Recarga en `onResume` y
   tras registrar un pago.

**Verificación:** `testDebugUnitTest` con los tests nuevos en verde; en un grupo con dos o
tres usuarios, la pestaña Saldos muestra a cada miembro con el importe correcto (la suma
cuadra con «mi saldo» de la cabecera); el filtro funciona; el historial entre dos muestra
gastos y pagos ordenados y el pago relleno deja el saldo en 0.

## 4. F25 — Historial de pagos del grupo y borrar un pago

**Dónde:** `GroupRepository`, nuevos `SettlementRow`, `adapter/SettlementAdapter`,
`res/layout/item_settlement.xml`, `GroupPaymentsFragment`, `fragment_group_payments.xml`,
`PairHistoryActivity`, `strings.xml`.

**Qué:**

1. `GroupRepository.getPayments(long groupId, long personId,
   RepositoryCallback<List<SettlementRow>>)`: los pagos del grupo de SQLite
   (`settlementDao.getByGroup`) con los nombres resueltos («Tú» para mí); si
   `personId > 0`, solo los que pagó o recibió esa persona. Ya vienen ordenados por fecha
   descendente.
2. `GroupRepository.deleteSettlement(long settlementId, RepositoryCallback<Void>)`:
   `RetrofitClient.API.deleteSettlement(id).execute()`; si es 204, `settlementDao.delete(id)`
   y `onSuccess(null)`; si no, el mensaje del servidor con `ApiErrors` (403 `NOT_CREATOR`,
   404 `NOT_FOUND`); sin red, `needs_connection`. Igual que `createSettlement`.
3. `GroupPaymentsFragment`: un `Spinner` de filtro **sencillo** con «Todos», «Tú» y un
   elemento por cada otro miembro («Con Ana»), y un `ListView` con `SettlementAdapter`
   (`item_settlement.xml`: «Ana → Pablo», «fecha · nota» e importe). Texto vacío
   `group_payments_empty`. Es una lista de consulta: pulsar no hace nada.
4. **Borrar** (en `GroupPaymentsFragment` y en los pagos de `PairHistoryActivity`):
   `setOnItemLongClickListener`; solo si `createdByMe`; si no, un `Toast`
   `settlement_delete_not_mine` («Solo puede borrarlo quien lo registró»). Pide conexión
   y confirmación (`MaterialAlertDialogBuilder`, `settlement_delete_confirm`); al borrar,
   `Toast` `settlement_deleted` y recarga la lista y la cabecera del grupo.

**Verificación:** registrar dos pagos y verlos en la pestaña Pagos con quién, a quién,
cuánto, fecha y nota; el filtro por persona funciona; borrar uno propio lo quita aquí, del
historial entre dos y cambia los saldos; intentar borrar uno ajeno da el aviso; sin
conexión no deja borrar.

## 5. F23 — Filtros en los gastos del grupo

**Dónde:** `GroupExpensesFragment`, `fragment_group_expenses.xml`, `GroupRepository`,
`strings.xml`.

**Qué:**

1. `GroupRepository.getExpenseRows(long groupId, ExpenseFilter filter, long payerId,
   RepositoryCallback<List<ExpenseRow>>)`: los gastos del grupo como hoy, filtrados en
   memoria por texto (concepto, sin distinguir mayúsculas), mes (`yyyy-MM`), categoría y,
   si `payerId > 0`, pagador. Reutiliza `ExpenseFilter` (el `Type` se ignora aquí: en un
   grupo todos son compartidos).
2. `GroupExpensesFragment`: arriba, un campo de búsqueda y tres `Spinner`: **mes** (los
   últimos 12, como `ExpensesFragment.setUpFilters`), **categoría** y **pagado por**
   («Todos», «Tú» y cada miembro). Cada cambio recarga. El texto vacío distingue «el grupo
   no tiene gastos» de `group_expenses_no_match` («Ningún gasto coincide con los filtros»).
3. Para que la etiqueta del mes no se corte (defecto conocido de Gastos), usa
   `android:layout_weight` y `android:minWidth` razonables o pon los filtros en dos filas.

**Verificación:** con varios gastos de distintos meses, categorías y pagadores, cada filtro
y su combinación muestran lo esperado; la búsqueda encuentra por concepto.

## 6. F26 — Inicio: deudas por persona y últimos pagos

**Dónde:** `HomeFragment`, `res/layout/fragment_home.xml`, `GroupRepository`, nuevo
`data/repository/HomeDebts`, `strings.xml`.

**Qué:**

1. `GroupRepository.getHomeDebts(RepositoryCallback<HomeDebts>)`: recorre todos mis grupos
   y devuelve:
   - `people`: `List<PersonBalance>` con `groupId` y `groupName` rellenos y **solo los
     distintos de 0**, por valor absoluto descendente;
   - `latestPayments`: `List<SettlementRow>` con `groupName`, los **5 más recientes** en
     los que pago o cobro yo.
   No dependen del mes elegido en Inicio (las deudas son las de hoy).
2. `fragment_home.xml`: debajo de «Te deben X € · Debes Y €», dos secciones con
   `LinearLayout` (como `layoutLatest`, sin `ListView` anidado):
   - **Con quién** (`home_people_title`): filas de `PersonBalanceAdapter` con el subtítulo
     del grupo («Ana te debe 20,00 € · Viaje a Sevilla»). Pulsar → `PairHistoryActivity`
     con ese grupo y esa persona. Vacío: `home_people_none` («Estás al día con todos»).
   - **Últimos pagos** (`home_payments_title`): filas de `SettlementAdapter` con el nombre
     del grupo. Pulsar → `GroupDetailActivity` con `EXTRA_TAB` = Pagos. Vacío:
     `home_payments_none`.
3. `HomeFragment.refresh()` pide también `getHomeDebts` y pinta las dos secciones.

**Verificación:** con deudas en dos grupos, Inicio muestra cada persona con su grupo y el
importe correcto (la suma de «te deben» y «debes» cuadra con los totales de arriba); los
últimos pagos salen en orden; pulsar abre el historial o la pestaña Pagos.

## 7. Qué se le cuenta al profesor (defensa)

- Más **fragments** (las tres pestañas, con `replace` en un `FragmentContainerView`) y más
  **custom list views** (`PersonBalanceAdapter`, `PairHistoryAdapter`, `SettlementAdapter`).
- **Edición e inserción de datos**: registrar y borrar pagos.
- **Lógica de dominio con tests**: `BalanceCalculator.pairwise` y por qué su suma coincide
  con el saldo total.
- Todo funciona **sin conexión** para consultar, porque se calcula con SQLite.

## 8. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Primera versión: decisiones de Marcos y encargo de F22–F26 para DeepSeek | Marcos (con IA, Opus) |
| 2026-12-17 | F22/F24: la lista de miembros y las filas de saldo muestran la foto de perfil de cada uno (petición de Marcos) | Marcos (con IA, Opus) |
| 2026-12-17 | Hechas en `dev/marcos`: F22, F24, F25 y F23 por DeepSeek (revisadas por Opus, con pequeños arreglos: `shareOf` sin reparto); F26 por Opus porque se agotó el límite gratuito de DeepSeek. Compilan y pasan los tests; falta probarlas en el dispositivo | Marcos (con IA, Opus) |
