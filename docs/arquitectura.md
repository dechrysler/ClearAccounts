# Arquitectura y patrones — ClearAccounts

> **Documento vivo.** Describe cómo está (o va a estar) construido el código. Si cambiáis algo de lo que pone aquí, actualizadlo en el mismo commit y apuntadlo en el [historial](#15-historial-de-cambios). Las plantillas de código de cada patrón están en la skill [`patrones-android`](../.agents/skills/patrones-android/SKILL.md).

## 1. Visión general

```text
 Móvil (app Android, Java)                                   Servidor (Marcos)
┌─────────────────────────────────────────────────┐        ┌──────────────────────────┐
│ UI: Activities + Fragments + ListView/Adapters  │        │ Spring Boot (REST/JSON)  │
│   │  (solo habla con los repositorios)          │        │  auth · gastos · grupos  │
│   ▼                                             │ HTTPS  │  liquidaciones · sync    │
│ Repositorios ──► ApiService (Retrofit + Gson) ──┼───────►│  imágenes                │
│   │      └─────► DAOs ──► SQLite (caché local)  │  JSON  │      │                   │
│   └────────────► ImageLoader ──► disco + memoria│        │      ▼                   │
│ SyncJobService (JobScheduler) ──► SyncRepository│        │  PostgreSQL (Docker)     │
│ NotificationHandler                             │        └──────────────────────────┘
└─────────────────────────────────────────────────┘
```

## 2. Tecnologías y versiones

| Pieza | Elección |
|---|---|
| Lenguaje | **Java** (compatibilidad 11). Nada de Kotlin ni Compose |
| Interfaz | Layouts XML, AndroidX `AppCompatActivity` y `Fragment`, Material Components |
| SDK | minSdk 30 (Android 11) · compileSdk y targetSdk 37 |
| Build | Gradle 9.6 (Kotlin DSL) · AGP 9.5.3 · catálogo `gradle/libs.versions.toml` · JDK 25 para Gradle |
| Red | Retrofit 3 + Gson (sesión 7b del curso) |
| BD local | SQLite con `SQLiteOpenHelper` (sesión 8b). **Sin Room** |
| Listas | `ListView` + `BaseAdapter` + `ViewHolder` (sesión 7). **Sin RecyclerView** en las listas de la rúbrica |
| Segundo plano | `ExecutorService` (sesiones 6 y 8b) · `JobService` + `JobScheduler` (sesión 9). **Sin WorkManager**: la rúbrica pide JobService |
| Notificaciones | `NotificationHandler` con canales (página de notificaciones del curso) |
| Backend | Spring Boot + PostgreSQL (ver [§13](#13-backend-propuesta-de-marcos)) |

### Dependencias aprobadas

> Esta lista y la regla de «preguntar antes» se refieren **solo a la app Android**. En el backend (`backend/`) rige la política de [§13](#13-backend-propuesta-de-marcos): se pueden usar librerías y starters conocidos y mantenidos del ecosistema Spring/Java, apuntándolos en ese apartado.

**Ya están en el proyecto** (`gradle/libs.versions.toml` y `app/build.gradle.kts`):

| Dependencia | Versión | Para qué |
|---|---|---|
| `androidx.appcompat:appcompat` | 1.8.0 | Base de las pantallas (F01.1) |
| `com.google.android.material:material` | 1.14.0 | Material Components y tema Material3 (F01.1) |
| `androidx.constraintlayout:constraintlayout` | 2.2.2 | Layouts (F01.1) |
| `androidx.activity:activity-ktx` | 1.13.0 | `ActivityResultContracts` (viene con el template) |
| `com.squareup.retrofit2:retrofit` y `converter-gson` | 3.0.0 | Red con Retrofit + Gson (F01.4) |
| `androidx.swiperefreshlayout:swiperefreshlayout` | 1.1.0 | Deslizar hacia abajo para sincronizar (F04, F07) |
| `com.journeyapps:zxing-android-embedded` | 4.3.0 | Generar y escanear el QR de invitación (F18) |
| `junit:junit`, `androidx.test.ext:junit`, `androidx.test.espresso:espresso-core` | — | Tests (vienen con el template) |

Versiones estables comprobadas en las fuentes oficiales: [AppCompat](https://developer.android.com/jetpack/androidx/releases/appcompat), [Material](https://github.com/material-components/material-components-android/releases/tag/1.14.0) y [ConstraintLayout](https://developer.android.com/jetpack/androidx/releases/constraintlayout).

**Cualquier otra dependencia: preguntar al equipo antes de añadirla** (regla del profesor).

## 3. Reglas de código (del curso y del equipo)

- Clases, métodos y variables en inglés; textos de la interfaz en `strings.xml` (español); comentarios en español.
- Comentar cada clase y cada método público (Javadoc) explicando **qué hace y por qué**, sobre todo los conceptos de Android.
- `findViewById` y listeners con lambdas (`v -> …`), como en las sesiones.
- **Prohibido**:
  - SQL en Activities o Fragments («no se permite escribir instrucciones SQL directamente desde MainActivity»).
  - Red o base de datos en el hilo principal; descargar imágenes dentro de `getView()`.
  - Crear Retrofit cada vez que se pulsa un botón.
  - `double` o `float` para dinero.
  - Activar HTTP sin cifrar «simplemente para solucionar un error de conexión».
  - Guardar contraseñas o tokens en texto claro.
- Antes de crear un modelo, mirar el JSON real que devuelve el backend: si los nombres no coinciden, Gson deja el campo a `null` sin avisar.
- Comparar strings con `equals()` poniendo la constante delante: `Intent.ACTION_SEND.equals(action)`.
- Los ids de recursos (`R.id.…`) no son constantes en este proyecto: usar `if / else if`, no `switch`.

## 4. Paquetes y clases

Paquete raíz `es.upm.clearaccounts`. **Este es el árbol real** (17/12/2026): las pantallas
(Activities y Fragments) se quedaron en el paquete raíz y no en `ui/`; es una decisión
tomada para no mover archivos ya probados.

```text
es.upm.clearaccounts
├── ClearAccountsApp            Application: inicializa SessionManager, aplica el tema y crea los canales
├── LoginActivity, RegisterActivity
├── MainActivity, HomeFragment, ExpensesFragment, GroupsFragment, ProfileFragment
├── ExpenseDetailActivity, ExpenseFormActivity
├── GroupDetailActivity, GroupFormActivity
├── JoinLinkActivity             recibe clearaccounts://join/123456 (F19)
├── Refreshable                  interfaz que implementan los fragments para recargarse al sincronizar
├── adapter
│   ├── ExpenseAdapter           BaseAdapter + ViewHolder de las filas de gastos (F04)
│   └── GroupAdapter             BaseAdapter + ViewHolder de las filas de grupos (F07)
├── data
│   ├── model                   User, Category, Group, GroupMember, Expense, ExpenseSplit, Settlement
│   │                           + enums GroupType, PaymentMethod, SplitType
│   ├── remote                  RetrofitClient (único), ApiService (endpoints), AuthInterceptor, ApiErrors
│   │   └── dto                 AuthResponse, LoginRequest, RegisterRequest, VerifyRequest, ResendCodeRequest,
│   │                           MessageResponse, ExpenseRequest, GroupRequest, JoinGroupRequest,
│   │                           SettlementRequest, UpdateMeRequest, SyncResponse, HealthResponse, ImageUploadResponse
│   ├── local                   ClearAccountsContract, ClearAccountsDbHelper
│   │   └── dao                 interfaces UserDao, CategoryDao, GroupDao, ExpenseDao, SettlementDao
│   │                           + implementaciones SQLite (SQLiteUserDao, SQLiteExpenseDao, SQLiteGroupDao,
│   │                           SQLiteCategoryDao, SQLiteSettlementDao)
│   ├── repository              AppExecutors, RepositoryCallback<T>, AuthRepository, SyncRepository (+ SyncResult),
│   │                           ExpenseRepository (+ ExpenseRow, ExpenseFilter, ExpenseDetail),
│   │                           GroupRepository (+ GroupRow, GroupDetail), ImageRepository, UserRepository,
│   │                           MonthSummary
│   └── image                   ApiUrls (ruta relativa → URL), ImageLoader (memoria + disco + red, prefetch/clearAll)
├── domain                      Money, SplitCalculator, BalanceCalculator (Java puro, con tests JUnit)
├── session                     SessionManager (token en memoria o cifrado), TokenCipher (Android Keystore),
│                               SessionActions (cerrar sesión y limpiar datos locales)
├── sync                        JobUtils, SyncJobService
├── notifications               NotificationHandler (canales y notificaciones), ChangeNotifier (decide qué notificar)
├── util                        NetworkUtils, DateUtils, ShareUtils, PhotoPicker, InviteCodes, Labels, Settings
└── view                        DonutChartView (gráfico circular con Canvas)
```

**Clases nuevas de F22–F26** (programadas el 17/12/2026 en `dev/marcos`; encargo en
[`tareas/F22-F26-grupo-saldos-pagos.md`](tareas/F22-F26-grupo-saldos-pagos.md)):

```text
es.upm.clearaccounts
├── GroupExpensesFragment, GroupBalancesFragment, GroupPaymentsFragment
│                                pestañas de GroupDetailActivity (TabLayout + replace en un FragmentContainerView)
├── GroupInfoActivity            miembros, código, invitar, compartir resumen y editar (F22)
├── PairHistoryActivity          saldo e historial (gastos y pagos) entre dos personas (F24)
├── SettlementDialogs            diálogo «Registrar pago» reutilizable (sale de GroupDetailActivity)
├── adapter                      + PersonBalanceAdapter, PairHistoryAdapter, SettlementAdapter
└── data/repository              + PersonBalance, PairHistory, SettlementRow, HomeDebts
                                 (GroupRepository: getPersonBalances, getPairHistory, getPayments,
                                 deleteSettlement, getExpenseRows y getHomeDebts)
```

`BalanceCalculator` gana `pairwise(me, memberIds, expenses, settlements)` (saldo entre dos,
[especificación 6.5](especificacion-funcional.md#65-saldos-y-deudas-simplificadas-f10)) y
`SettlementDao` gana `getBetween(groupId, userA, userB)`. Sin cambios en el backend ni en el
esquema de SQLite.

## 5. Capas y flujo de datos

Patrón de la sesión 8b ampliado con red: **Modelo → Contract → DbHelper → DAO → Repositorio → UI**.

- La **UI** solo habla con los **repositorios**; nunca con Retrofit ni con SQL directamente.
- **Lecturas**: siempre de SQLite (a través de los DAOs). Por eso la app funciona sin conexión sin código extra.
- **Escrituras** (crear, editar, borrar): repositorio → servidor → si va bien, guarda la respuesta en SQLite → avisa a la UI → la UI recarga desde SQLite. Sin conexión: error «Necesitas conexión».
- **Sincronización**: `SyncRepository` → `GET /api/sync?since=…` → guarda todo en SQLite dentro de una transacción → guarda `serverTime` → devuelve qué hay nuevo (para las notificaciones).
- La lógica de repartos y saldos vive en `domain/` (Java puro, sin Android) para probarla con JUnit.

## 6. Hilos

- `AppExecutors` tiene un `ExecutorService` compartido para red y base de datos, y un ejecutor del hilo principal (`Handler(Looper.getMainLooper())`).
- Los repositorios hacen el trabajo en segundo plano (Retrofit con `execute()`, que es síncrono, **dentro** del executor) y entregan el resultado con `RepositoryCallback<T>` en el hilo principal.
- En la UI, al recibir el resultado: en Activities `if (isFinishing() || isDestroyed()) return;` y en Fragments `if (!isAdded()) return;` (patrón de la sesión 8b).
- `ImageLoader` usa su propio grupo pequeño de hilos (2).

## 7. Red (Retrofit)

- `RetrofitClient` con miembros `static final` (se crea una sola vez): `baseUrl(BuildConfig.API_BASE_URL)` (tiene que acabar en `/`), `GsonConverterFactory`, timeouts de 5 s (conexión) y 10 s (lectura).
- `AuthInterceptor` (de OkHttp, que viene con Retrofit) añade `Authorization: Bearer <token>` si hay sesión.
- `ApiService` refleja exactamente los endpoints de [modelo-datos-y-api.md](modelo-datos-y-api.md); las rutas se escriben sin `/` inicial (`"api/sync"`).
- Respuestas: comprobar `isSuccessful()` y que `body()` no sea `null`. Con 401 → `SessionManager.logout()` y volver a Login. El resto de errores se leen del JSON `{error, message}`.

## 8. Base de datos local (SQLite)

- Archivo `clearaccounts.db`, versión 1. `ClearAccountsContract` (clase `final` con constructor privado) tiene una clase `…Entry implements BaseColumns` por tabla con los nombres de la tabla y de las columnas.
- Las tablas son una copia de las del servidor (ver [modelo, §4](modelo-datos-y-api.md#4-sqlite-caché-local)): `_id` guarda el id del servidor.
- Los DAOs usan `ContentValues`, `insertWithOnConflict(…, CONFLICT_REPLACE)` para guardar lo que llega del servidor, `query` con selección y argumentos (`"_id = ?"`), `Cursor` en try-with-resources y `getColumnIndexOrThrow`.
- Si del servidor llega algo con `deleted: true`, se borra la fila local.
- Al sincronizar, todo se guarda en una transacción (`beginTransaction` / `setTransactionSuccessful` / `endTransaction`).
- **Migraciones**: como SQLite es solo una caché del servidor, al subir `DATABASE_VERSION` se borran y recrean las tablas y se fuerza una sincronización completa (no se pierde nada). **Ojo (17/12/2026):** hasta F29, `onUpgrade` recreaba las tablas pero no reiniciaba `lastServerTime`, así que la sincronización siguiente solo habría traído lo cambiado y los datos antiguos se habrían perdido en el móvil. F29 sube la versión a 2 (columna `co_owner_id` en grupos) y arregla esto: `onUpgrade` también borra `lastServerTime` de `sync_prefs`. Es una diferencia consciente con la sesión 8b (allí se usa `ALTER TABLE` porque los datos solo existen en el móvil) y hay que saber explicarla.
- `SharedPreferences` (sesión 8a, siempre con `apply()`):
  - `session_prefs`: token cifrado (`encrypted_token`) e id de usuario; solo se escribe si se marcó «Mantener sesión iniciada». Está excluido de la copia de seguridad automática (`backup_rules.xml`).
  - `sync_prefs`: `lastServerTime` y hora de la última sincronización.
  - `settings_prefs`: preferencias de notificaciones (gastos compartidos y liquidaciones) y modo de tema (`theme_mode`: claro, oscuro o sistema).

## 9. Imágenes

- Las URLs de imágenes que devuelve el backend son **rutas relativas** (`images/9b…e2.jpg`); `ApiUrls.resolve(path)` les pone delante `BuildConfig.API_BASE_URL`. Así funcionan igual con el backend en local y en el servidor.
- `ImageLoader.load(path, imageView, placeholderRes)`: pone el placeholder, guarda la ruta en el `tag` de la vista y busca en segundo plano: memoria (`LruCache`) → archivo en `getFilesDir()/images/` → descarga con `HttpURLConnection`. Al terminar, solo pinta la imagen si el `tag` sigue siendo la misma ruta (las filas del `ListView` se reutilizan). Usa un pool de 2 hilos.
- Así `getView()` nunca descarga nada (solo se la pide al loader) y las imágenes se ven sin conexión.
- `ImageLoader.prefetch(path)`: descarga sin pintar; `SyncRepository` lo llama con los iconos de categoría, imágenes de grupo, tickets y avatares que llegan en `/api/sync` para que estén disponibles offline.
- `ImageLoader.clearAll()`: borra la caché de memoria y los archivos de disco (al cerrar sesión, desde `SyncRepository.clearLocalData`).
- Subida: `ImageRepository.upload(uri, callback)` reduce la foto a 1280 px como máximo y la guarda en JPEG al 80 % en la caché → `POST /api/images` (multipart) → devuelve la ruta que se guarda en el gasto, el grupo o el usuario.
- Fotos de cámara: `util/PhotoPicker` crea el archivo en `getCacheDir()/camera/` y pasa su URI de `FileProvider` a la cámara (`ActivityResultContracts.TakePicture`); conserva la URI al girar la pantalla. Galería: Photo Picker (`ActivityResultContracts.PickVisualMedia`), que no necesita permisos.
- Compartir una imagen (F15): `ShareUtils.shareImage` copia el archivo a `getCacheDir()/shared/` (expuesto en `file_paths.xml`) y lanza `ACTION_SEND` con `FileProvider.getUriForFile`.

## 10. Sincronización en segundo plano (JobService)

- `JobUtils` (clase `final` con constructor privado, como en la sesión 9):
  - `schedulePeriodicSync(ctx)`: `JOB_ID_PERIODIC = 1001`, `setPeriodic(15 * 60 * 1000L)` (mínimo de Android), `setRequiredNetworkType(NETWORK_TYPE_ANY)` y `setPersisted(true)` (necesita `RECEIVE_BOOT_COMPLETED`). Se programa al iniciar sesión y al abrir la app si no lo estaba.
  - `scheduleSyncNow(ctx)`: `JOB_ID_NOW = 1002`, sin periodo y con `setOverrideDeadline(…)` corto, para «Sincronizar ahora». No se mezclan periodo y deadline en el mismo job.
  - `cancelAll(ctx)` al cerrar sesión.
- `SyncJobService extends JobService`: `onStartJob` se ejecuta en el hilo principal → manda la sincronización al executor, devuelve `true` y llama a `jobFinished(params, !ok)` al terminar; `onStopJob` cancela el `Future` y devuelve `true` (reintentar).
- Manifest: `<service android:name=".sync.SyncJobService" android:permission="android.permission.BIND_JOB_SERVICE" android:exported="false" />`.
- Tras sincronizar, `ChangeNotifier` (en `notifications/`) mira qué es nuevo para el usuario actual y pide las notificaciones a `NotificationHandler` (reglas en la [especificación, 6.11](especificacion-funcional.md#611-notificaciones-f11)). `SyncJobService` llama a `SyncRepository.syncBlocking()` y programa las notificaciones él mismo a través de `SyncRepository`/`ChangeNotifier`.
- Demo: forzar el job con `adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001`.

## 11. Notificaciones

- `NotificationHandler extends ContextWrapper` (patrón del curso) crea los canales `shared_expenses` (importancia alta) y `settlements` (normal) y construye las notificaciones con `Notification.Builder(context, channelId)` (API 26+, válido con minSdk 30). `ChangeNotifier` (paquete `notifications/`) decide qué notificar tras cada sincronización (hace falta que SQLite ya tenga los usuarios y grupos para poner los nombres).
- Al pulsar: `PendingIntent.getActivity(…, FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE)` hacia el detalle.
- Permiso `POST_NOTIFICATIONS` (Android 13+) pedido desde MainActivity con `registerForActivityResult(new ActivityResultContracts.RequestPermission(), …)`; si se deniega, la app sigue funcionando.
- Cada notificación usa como id el del gasto o la liquidación (con una etiqueta por tipo), así no se duplican.

## 12. Sesión, configuración y seguridad

- **Sesión**: `SessionManager` guarda el token en memoria y, si se marcó «Mantener sesión», también cifrado en `session_prefs`. `TokenCipher` cifra con AES/GCM usando una clave del **Android Keystore** (la clave nunca sale del dispositivo). Nunca se guarda la contraseña. `session_prefs` se excluye de la copia de seguridad automática (la clave del Keystore no se copia y el token no se podría descifrar). El token es un **JWT que caduca a los 30 días**: cuando el servidor responde 401 (caducado o manipulado), la app borra la sesión y vuelve al login.
- **Cerrar sesión**: `POST /api/auth/logout` (si hay conexión), borrar las `SharedPreferences`, `context.deleteDatabase("clearaccounts.db")`, borrar `files/images`, `JobUtils.cancelAll` y cancelar las notificaciones.
- **URL del servidor**: se elige en `local.properties` (no se sube a git) con `clearaccounts.backend`: `prod` (por defecto: `https://api-clearaccounts.marcoszhou.dev/`) o `local` (backend en el PC: `http://10.0.2.2:8080/` en el emulador; en un **móvil real por USB**, `adb reverse tcp:8080 tcp:8080` en el PC y `clearaccounts.apiBaseUrl=http://localhost:8080/`). Para una URL concreta se usa `clearaccounts.apiBaseUrl=http://192.168.x.x:8080/`, que tiene prioridad. `app/build.gradle.kts` la valida y crea `BuildConfig.API_BASE_URL`.
- **HTTP sin cifrar**: `res/xml/network_security_config.xml` lo permite **solo** para `10.0.2.2` y `localhost` (emulador y móvil por USB contra el backend local). Si para una prueba hace falta otra IP, se añade en local y no se sube. Con el entorno por defecto (`prod`, HTTPS) no se necesita.
- **Red local en Android 17**: al ejecutar la app con target SDK 37 en Android 17 o superior, `LoginActivity` y `RegisterActivity` solicitan `ACCESS_LOCAL_NETWORK` antes de conectar cuando el host de `BuildConfig.API_BASE_URL` es local (`10.0.2.2`, `localhost` o IP privada). Si se deniega, detienen la petición e informan al usuario. Véase la [documentación oficial](https://developer.android.com/privacy-and-security/local-network-permission).
- **Estado actual de F02 (17/12/2026)**: hecho y probado en emulador: login, «Mantener sesión» (token cifrado), registro con código de 6 dígitos enviado por correo y verificación desde la app. El cierre de sesión está implementado (`SessionActions.logout`) pero pendiente de probar.
- **Repo público**: ningún secreto en git (contraseñas, tokens, `.env`, keystores, IP o credenciales del servidor).
- **Manifest** (lo van completando las funcionalidades): permisos `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_LOCAL_NETWORK`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED` y `CAMERA`; el `FileProvider` (`${applicationId}.fileprovider`, rutas en `res/xml/file_paths.xml`: `cache/camera/` y `cache/shared/`); el `SyncJobService`. `exported="true"`: `LoginActivity` (launcher) y `JoinLinkActivity` (`clearaccounts://join/…`, F19); las demás, `false`. `CaptureActivity` de ZXing se declara en vertical.
- **Cámara y ZXing**: la librería del QR añade el permiso `CAMERA` al manifest. Si la app declara `CAMERA`, abrir la cámara del sistema exige tener el permiso concedido (si no, `SecurityException`). Por eso se pide `CAMERA` en tiempo de ejecución **siempre** antes de hacer una foto.

## 13. Backend (propuesta de Marcos)

Carpeta `backend/` de este repo (no entra en el ZIP de la entrega). Lo decide y mantiene Marcos; las convenciones detalladas están en la skill [`backend-spring`](../.agents/skills/backend-spring/SKILL.md).

- Spring Boot (última versión estable) · Java 25 (o 21) · Maven con wrapper (`mvnw`).
- Módulos: Spring Web, Spring Data JPA, Validation, **Spring Security + OAuth2 Resource Server** (JWT HS256) y driver de PostgreSQL.
- Paquetes reales (`backend/src/main/java/es/upm/clearaccounts/backend/`), cada uno con controller, service, repository, entidades y DTOs: `auth`, `user`, `category`, `group`, `expense`, `settlement`, `sync`, `image` y `common`; además `mail/` (envío de correo con `EmailService`) y `security/` (configuración de Spring Security, `SecurityConfig`).
- Login con **JWT firmado HS256** (`iss=clearaccounts`, `sub` = id del usuario, `exp` = 30 días). No hay tabla `sessions`: el `JwtDecoder` valida en cada petición la firma y los claims (`iss` = `clearaccounts`, `exp` obligatorio y no pasado, `sub` obligatorio y numérico) y el usuario se lee del claim `sub` (`CurrentUser.id(jwt)`). El logout responde 204 pero no invalida el token (la app borra el suyo). Los 401/403 de seguridad los escriben dos lambdas de `SecurityConfig` (no hay clases `Rest…Handler`).
- **Login a mano**: `AuthService.login` busca el usuario con `UserRepository.findByEmail` y compara con `passwordEncoder.matches` (BCrypt); si el correo no existe compara contra un hash ficticio para tardar lo mismo. No se usa `AuthenticationManager` ni `UserDetailsService`: así solo hay una forma de comprobar contraseñas (también la usa `verify`) y menos piezas que explicar. El **token** sí se sigue validando con el resource server estándar de Spring.
- **Filas antiguas (desde B08, 17/12/2026):** el servidor ya tiene datos reales, así que `ddl-auto=update` debe poder aplicar cualquier cambio sobre tablas con filas: las columnas nuevas admiten `null` o llevan valor por defecto; no se renombran ni se borran columnas ni se cambia su tipo. `docker compose down -v` solo vale para la BD **local**. Ver [`backend-guia.md` §9.1](backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor).
- **Librerías en el backend**: se pueden usar librerías y herramientas ya hechas del ecosistema Spring/Java (Spring Security, starters de Spring Boot, etc.) en vez de programarlo a mano. Criterio: que sean conocidas y mantenidas, que se apunten en esta sección con para qué sirven y que el equipo sepa explicarlas.
- **Documentación de la API**: `springdoc-openapi-starter-webmvc-ui` **3.2.1** (rama 3.x, la compatible con Spring Boot 4; está compilada contra Boot 4.2.0). Lee los controladores, los DTOs y las anotaciones `@Operation`/`@ApiResponse`/`@Schema` y genera solo el documento **OpenAPI** en `/v3/api-docs` y la página **Swagger UI** en `/swagger-ui.html`, desde la que se prueba la API (botón «Authorize» con el JWT). Documentación **mínima**: `@Tag` en cada controlador, `@Operation(summary)` en cada método y `@SecurityRequirements` (vacío) en los públicos; `@Schema(example)` solo para los ejemplos de los DTOs de entrada. Sin `@ApiResponse`: los errores y los campos se documentan en el contrato. No cambia el comportamiento: el contrato sigue siendo [`modelo-datos-y-api.md`](modelo-datos-y-api.md). En el servidor de despliegue se apaga con `SWAGGER_ENABLED=false`.
- Imágenes en una carpeta del servidor (volumen de Docker), servidas en `/images/{archivo}` con nombres aleatorios (UUID).
- PostgreSQL en Docker (`docker-compose.yml`); configuración por variables de entorno (`.env` no se sube; `.env.example` sí). En local, Spring **importa `backend/.env`** (`spring.config.import: optional:file:.env[.properties]`), el mismo archivo que usa `docker compose`. Los secretos **no tienen valor por defecto** en `application.yml`: `DB_PASSWORD` y `JWT_SECRET` (clave de al menos 32 bytes) son obligatorios y, si faltan, el backend no arranca y dice cuáles faltan. La duración del token se ajusta con `JWT_EXPIRATION_DAYS`.
- Versiones elegidas (B01): **Spring Boot 4.2.0** y **Java 25**. En Boot 4 el starter web se llama `spring-boot-starter-webmvc`.
- Esquema: **`ddl-auto=update`** (decidido por Marcos): Hibernate crea las tablas a partir de las clases `@Entity`. Sin Flyway.
- Correo en desarrollo: **Mailpit** en Docker (SMTP `1025`, bandeja web `http://localhost:8025`). En el servidor (B08) se usa el SMTP de Gmail con autenticación (`MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_SSL`), con valores por defecto que dejan el local igual.
- El backend también se levanta en Docker (**Dockerfile multi-etapa** + servicio `backend` en `docker-compose.yml`) para que el equipo de Android no necesite Java ni Maven: basta `docker compose up -d --build` en `backend/`. Dentro de Docker el backend usa `postgres` y `mailpit` como host (variables `DB_URL` y `MAIL_HOST` del compose). Para desarrollar con `mvnw` se levantan solo `postgres` y `mailpit`.
- **Estado (17/12/2026)**: hechos y probados **B01–B07**: health, registro con código + login JWT + `GET /api/me` + logout, categorías e imágenes, gastos, grupos y unirse con código, liquidaciones, `GET /api/sync` y `PUT /api/me`. **115 tests en verde** (`.\mvnw.cmd test`). Swagger muestra todos los controladores. Desde el despliegue (B08) **la BD del servidor tiene datos reales**: se aplica la regla de filas antiguas de más arriba.
- **Despliegue (B08): hecho el 17/12/2026** en `https://api-clearaccounts.marcoszhou.dev`. Cadena: Cloudflare (CNAME con proxy) → Cloudflare Tunnel → Nginx en Docker (certificado wildcard) → contenedor `clearaccounts-backend:8080` por la red Docker `proxy`. `backend/docker-compose.prod.yml`: sin puertos publicados, volúmenes `pgdata` y `uploads`, `SWAGGER_ENABLED=false`, SMTP de Gmail. En local sigue igual (`cd backend; Copy-Item .env.example .env; docker compose up -d --build`). **La app apunta al servidor por defecto** (`clearaccounts.backend=prod`, ver §12); la excepción de HTTP sin cifrar de `network_security_config.xml` se mantiene solo para `10.0.2.2` y `localhost`, que se usan con `clearaccounts.backend=local`. Detalle en [`backend-guia.md` §9](backend-guia.md#9-despliegue-en-el-servidor-b08). No hace falta CORS: el cliente es una app móvil.

## 14. Decisiones y alternativas

| Decisión | Alternativa descartada | Motivo |
|---|---|---|
| Retrofit + Gson | `HttpURLConnection` a mano | Se enseña en la sesión 7b y es menos código |
| Retrofit `execute()` dentro de un `ExecutorService` | Solo `enqueue()` | Deja claro el «hilo en segundo plano» del requisito y sirve igual dentro del JobService |
| JobService + JobScheduler | WorkManager (el profesor lo recomienda) | La rúbrica pide JobService explícitamente |
| `ListView` + `BaseAdapter` | RecyclerView | La rúbrica dice «custom list view» |
| Escrituras solo con conexión | Escritura offline con cola | Sin conflictos de sincronización; hay 12 días |
| Repartos y saldos calculados en la app | En el servidor | Funcionan sin conexión y se prueban con JUnit; el servidor solo valida |
| **JWT firmado HS256** con Spring Security + OAuth2 Resource Server | Token opaco guardado en `sessions` (lo anterior) | Decisión de Marcos: usar el estándar de Spring, sin tabla de sesiones ni interceptor propio; contra: el logout no invalida el token hasta que caduca (30 días) |
| Login con BCrypt a mano en `AuthService` | `AuthenticationManager` + `UserDetailsService` + `DaoAuthenticationProvider` | Una sola forma de comprobar contraseñas y menos piezas que explicar; el token sigue validándose con el resource server estándar |
| Hasta B08, sin código para filas antiguas: se recrea la BD local (`docker compose down -v`). **Desde B08 (17/12)**: columnas nuevas con `null` o valor por defecto, sin renombrar ni borrar columnas | Flyway/Liquibase con migraciones | Hasta B08 no había datos que conservar; ahora el servidor sí los tiene, pero para un proyecto de curso basta con cambios aditivos y `ddl-auto=update` |
| Swagger mínimo (`@Tag` + `@Operation(summary)`) | Anotar cada respuesta y cada campo | El contrato ya está en `modelo-datos-y-api.md`; menos ruido en los controladores |
| 409 `CONFLICT` genérico en `GlobalExceptionHandler` | Un error por cada restricción de la BD | Cada servicio traduce sus casos concretos (p. ej. `verify` → `EMAIL_TAKEN`); el resto no se filtra como 500 |
| SQLite como caché (se recrea al cambiar de versión) | Migraciones con `ALTER TABLE` | El servidor tiene todos los datos |
| Importes en céntimos (`long`) | `double` | Sin errores de redondeo |
| Cargador de imágenes propio | Glide | Igual que la sesión 7 y necesario para el modo offline |
| Rutas de imagen relativas | URLs absolutas | Funcionan igual con el backend local y el desplegado |
| Pestañas del grupo con `TabLayout` + `replace` de Fragments (F22) | `ViewPager2` con deslizamiento | Es el patrón de fragments del curso y no añade dependencias; el deslizamiento no aporta nada a la rúbrica |
| Saldo entre dos personas (`pairwise`) en la pestaña Saldos e Inicio, y las deudas simplificadas como «pagos sugeridos» (F24) | Solo deudas simplificadas | La simplificación puede mandarte pagar a alguien con quien no compartiste nada y no explica de dónde sale la deuda; el saldo entre dos sí, y su suma cuadra con el saldo total |
| Saldos e historiales calculados en la app con SQLite (F24–F26) | Endpoints nuevos en el backend | `/api/sync` ya trae gastos, partes y pagos; así funciona sin conexión y no se toca el servidor, que ya tiene datos |

## 15. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión | Marcos (con IA) |
| 2026-12-05 | F01.1: actualización de AppCompat a 1.8.0, Material a 1.14.0 y ConstraintLayout a 2.2.2 | chrysler (con IA) |
| 2026-12-05 | §13: B01 hecho — Spring Boot 4.2.0, Java 25, `ddl-auto=update` y Mailpit | Marcos (con IA) |
| 2026-12-05 | Fuera el canal de notificación de presupuesto (presupuestos descartados) | Marcos (con IA) |
| 2026-12-05 | §13: Spring Security + JWT HS256 (OAuth2 Resource Server), sin tabla `sessions`, `JWT_SECRET` y política de librerías del backend; §2 aclara que las dependencias aprobadas son solo de la app Android | Marcos (con IA) |
| 2026-12-06 | §13: `springdoc-openapi-starter-webmvc-ui` 3.2.1 (compatible con Boot 4) para la documentación OpenAPI en `/v3/api-docs` y Swagger UI en `/swagger-ui.html` | Marcos (con IA) |
| 2026-12-06 | §13 (B02.5): Spring importa `backend/.env`, sin secretos por defecto (`DB_PASSWORD` y `JWT_SECRET` obligatorios); el `JwtDecoder` valida también `iss`, `exp` y `sub` | Marcos (con IA) |
| 2026-12-06 | §13/§14 (B02.6): login con BCrypt a mano (sin `AuthenticationManager`), regla de filas antiguas hasta B08, Swagger mínimo y 409 `CONFLICT` genérico | Marcos (con IA) |
| 2026-12-06 | §13: el backend también se levanta en Docker (Dockerfile multi-etapa + servicio `backend` en compose) para que el equipo no necesite Java | Marcos (con IA) |
| 2026-12-16 | F01: integración de la base de dev/ivan en dev/chrysler; se conservan las pantallas, la cámara y las versiones de las librerías de chrysler | chrysler (con IA) |
| 2026-12-16 | F02: login real, solicitud de registro y permiso de red local en Android 17; sesión en memoria y verificación del registro desde la app pendiente | chrysler (con IA) |
| 2026-12-17 | §2 dependencias reales (Retrofit 3.0.0, SwipeRefreshLayout 1.1.0, ZXing 4.3.0 ya en el proyecto); §4 árbol real (pantallas en el paquete raíz, `adapter/`, `view/`, `util/`…); §8–§12 (`prefetch`/`clearAll`, `PhotoPicker`, `SessionActions`, `SessionActions.logout`, `ACCESS_LOCAL_NETWORK`, tema DayNight, cierre de sesión); §13 paquetes reales (`mail/`, `security/`, `settlement/`, `sync/`), estado B01–B07 y despliegue B08 pendiente (backend solo local) | Marcos (con IA) |
| 2026-12-17 | §13: B08 desplegado (cadena Cloudflare Tunnel → Nginx → contenedor, compose de producción, SMTP de Gmail) | Marcos (con IA) |
| 2026-12-17 | §13/§14: regla de filas antiguas desde B08 (columnas nuevas con `null` o valor por defecto, sin renombrar ni borrar) | Marcos (con IA) |
| 2026-12-17 | §5: entorno de la app en `local.properties` (`prod` por defecto, `local` para el backend del PC) | Marcos (con IA) |
| 2026-12-17 | §13: la BD del servidor ya tiene datos reales y la app apunta al servidor por defecto (quitadas las frases de «aún en local») | Marcos (con IA) |
| 2026-12-17 | §4: clases nuevas de F22–F26 (pestañas del grupo, GroupInfoActivity, PairHistoryActivity, adaptadores y `BalanceCalculator.pairwise`); §14: decisiones de pestañas con `replace`, saldo entre dos y cálculo en la app | Marcos (con IA) |
| 2026-12-17 | §4: las clases de F22–F26 ya están programadas (y los métodos nuevos de `GroupRepository`) | Marcos (con IA) |
| 2026-12-17 | §8: la migración de SQLite debe reiniciar `lastServerTime` (no lo hacía); F29 lo arregla al pasar a la versión 2 por el copropietario | Marcos (con IA) |
