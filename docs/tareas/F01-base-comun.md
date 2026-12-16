# Encargo F01 — Base común de Android (chrysler)

> **Estado (17/12/2026): completada.** Las subtareas F01.1–F01.5 las hizo **ivan** y F01.6–F01.7 **chrysler**; F01.8 (datos de prueba) no se hizo por ser opcional. El estado actual del proyecto está en [`docs/estado-del-proyecto.md`](../estado-del-proyecto.md).

> **Para el agente de IA de chrysler.** Lee también [`AGENTS.md`](../../AGENTS.md) y los documentos de [`docs/`](../). Esta tarea es lo primero que se hace en la app Android y **bloquea al resto del equipo**: el objetivo es tenerla en `main` en 24–48 h (antes del lunes 7/12 por la noche).
>
> **Es una tarea grande: hazla por subtareas (F01.1 → F01.7), una por sesión, y pregúntale a chrysler antes de cada una.** No decidas tú lo que está en la lista de preguntas.

## Objetivo

Dejar el esqueleto sobre el que los demás construyen sus pantallas sin pisarse: estructura de paquetes, dependencias, modelos, base de datos local, cliente de red, cargador de imágenes y la navegación con las pantallas vacías.

**No** implementa funcionalidades de usuario (login real, listas con datos, formularios, sincronización…): eso son F02–F11.

## Antes de empezar

1. Comprueba que estás en `dev/chrysler` y que no hay cambios sin commitear (`git status`). Si los hay, pide a chrysler que haga commit.
2. Trae lo último de `main` (pide permiso antes de `git fetch origin` y `git merge origin/main`).
3. Lee `docs/arquitectura.md` (§2–§12), `docs/modelo-datos-y-api.md` (§1–§4) y la skill `patrones-android`.
4. Explícale a chrysler el plan de la subtarea y hazle las preguntas de abajo que le correspondan **antes** de escribir código.

## Subtareas

| Sub | Qué | Hecho cuando… |
|---|---|---|
| F01.1 | **Configuración**: dependencias aprobadas (Retrofit 3 + converter-gson y SwipeRefreshLayout) en `libs.versions.toml` y `app/build.gradle.kts`; `buildFeatures { buildConfig = true }` y `BuildConfig.API_BASE_URL` leído de `local.properties` (`clearaccounts.apiBaseUrl`, por defecto `http://10.0.2.2:8080/`); `network_security_config.xml` (HTTP solo para `10.0.2.2` y `localhost`); permisos `INTERNET` y `ACCESS_NETWORK_STATE`; clase `ClearAccountsApp` registrada en el manifest | Compila y existe `BuildConfig.API_BASE_URL` |
| F01.2 | **Modelos** en `data/model`: `User`, `Category`, `Group`, `GroupMember`, `Expense`, `ExpenseSplit`, `Settlement` y los enums `GroupType`, `PaymentMethod`, `SplitType`, con los campos del contrato (§3). Y `domain/Money` (formatear céntimos en español y convertir texto ↔ céntimos) con tests JUnit | Tests de `Money` en verde |
| F01.3 | **SQLite**: `ClearAccountsContract` (una `Entry` por tabla), `ClearAccountsDbHelper` (crea todas las tablas; `onUpgrade` las recrea, ver arquitectura §8), DAOs (interfaz + implementación SQLite) con al menos `upsert`, `getById` y las consultas básicas, `AppExecutors` y `RepositoryCallback<T>` | La BD se crea con todas las tablas (compruébalo con App Inspection → Database Inspector) |
| F01.4 | **Red**: `RetrofitClient` (único), `ApiService` con todos los endpoints del contrato (aunque el backend aún no exista), DTOs y `AuthInterceptor` (que lea el token de lo que se acuerde en la pregunta de F01.4) | Compila; si el backend está arrancado, `GET /api/health` responde |
| F01.5 | **Imágenes**: `ImageLoader` (memoria `LruCache` + disco `files/images` + descarga en segundo plano; comprueba el `tag` antes de pintar) | Con una ruta de prueba la imagen aparece, y después se ve sin conexión |
| F01.6 | **Navegación y pantallas vacías**: `MainActivity` con `BottomNavigationView` (Inicio, Gastos, Grupos, Perfil) + `FragmentContainerView`; los 4 fragments con un layout provisional; las Activities `LoginActivity`, `RegisterActivity`, `ExpenseDetailActivity`, `ExpenseFormActivity`, `GroupDetailActivity` y `GroupFormActivity` registradas en el manifest, con su layout y su título | Se navega entre las 4 pestañas y todas las pantallas abren |
| F01.7 | **Tema y recursos**: colores de la marca, estilos básicos (fila de lista, botones), iconos vectoriales de la barra inferior y un icono provisional de categoría, `strings.xml` ordenado por secciones | Se ve coherente en modo claro y oscuro |
| F01.8 (opcional) | **Datos de prueba**: `DebugDataSeeder` que, solo en debug, rellena SQLite con usuarios, grupos y gastos falsos, para que los demás puedan maquetar sus pantallas antes de que el backend esté listo | Al arrancar en debug hay datos en las tablas |

Al terminar todas: `.\gradlew.bat assembleDebug testDebugUnitTest` en verde, actualizar `docs/arquitectura.md` si los nombres reales cambian, Pull Request `F01: base común` a `main` y avisar al grupo para que todos traigan `main` a su rama.

## Preguntas que tienes que hacerle a chrysler (antes de la subtarea correspondiente)

- **F01.1**: ¿Actualizamos las versiones antiguas del template (appcompat 1.6.1, material 1.10.0, constraintlayout 2.1.4…) a las actuales? ¿Qué URL de backend se pone por defecto?
- **F01.2**: ¿Modelos inmutables (campos `final` + constructor, como en la sesión 8b) o con getters y setters? ¿Los DTOs de red y los modelos son las mismas clases o clases distintas?
- **F01.3**: ¿Un DAO por tabla o agrupados (por ejemplo, que `GroupDao` gestione también los miembros)? ¿Qué consultas dejamos hechas ya para que los demás no tengan que tocar los DAOs?
- **F01.4**: ¿Dejamos un `SessionManager` mínimo (token en memoria) o una interfaz `TokenProvider` que completará F02?
- **F01.6**: ¿`LoginActivity` ya como pantalla de inicio con un botón provisional «Entrar» que abre MainActivity, o MainActivity como inicio hasta que esté F02? Al cambiar de pestaña, ¿`replace` (como en el curso; se pierde el estado de la pestaña) u ocultar y mostrar?
- **F01.7**: ¿Colores? Propuesta a partir del PDF: verde de la maqueta (aprox. `#17876D`) como principal y verde oscuro (aprox. `#173A32`). ¿Cambiamos el icono de la app?
- **F01.8**: ¿Hacemos los datos de prueba? Ayudan mucho a los demás mientras Marcos termina el backend.

## Límites

- Solo la base: nada de login real, listas con datos, formularios ni sincronización.
- Sigue el contrato de `docs/modelo-datos-y-api.md`. Si ves algo mal o que falta, **díselo a chrysler** para que lo hable con Marcos y se actualice el documento.
- Solo dependencias aprobadas. Nada de Kotlin ni Compose.
- Comenta cada clase en español explicando para qué sirve y cómo la usarán los demás: es la base y la tienen que entender todos.

## Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Nota de estado: F01 completada (F01.1–F01.5 por ivan, F01.6–F01.7 por chrysler, F01.8 opcional no hecho) y enlace a `estado-del-proyecto.md` | Marcos (con IA) |
