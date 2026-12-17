# Cambios de Marcos en `dev/marcos` para chrysler (y su IA)

> **Para chrysler y el agente de IA que le ayuda.** Fecha: **17/12/2026**. Marcos fusionó tu
> rama (`dev/chrysler`, con la base F01 y tus pantallas de login/registro y formulario de
> grupo) en `dev/marcos` el 16/12 y completó la app entera contra el backend. Si vuelves a
> trabajar sobre tu rama, lee esto primero para no pisar lo que ya funciona. Estado general:
> [`docs/estado-del-proyecto.md`](../estado-del-proyecto.md).

## 1. Qué se conservó de tu rama y qué se cambió

La idea fue **conservar tus pantallas, su estilo (campos redondeados, foto de registro,
validación del formulario de grupo, cámara del grupo) y las versiones de las librerías**, y
conectar todo con los repositorios reales y el backend.

### Pantallas y clases tuyas que se modificaron

| Archivo | Qué se cambió y para qué |
|---|---|
| `LoginActivity` | Si hay sesión guardada (`SessionManager.isLoggedIn()`), entra directo en `MainActivity` sin mostrar el formulario. Usa `cbRememberSession` («Mantener sesión iniciada»): el login pasa ese check a `SessionManager.startSession(token, userId, remember)` (el token se guarda cifrado con Android Keystore). Antes de conectar pide `ACCESS_LOCAL_NETWORK` en Android 17+ (`NetworkUtils.needsLocalNetworkPermission`). Campos y validación de correo/contraseña: se conservaron. |
| `RegisterActivity` | Se conservó el formulario y su validación. Al pulsar «Registrarse» se llama a `AuthRepository.register` y se abre el **diálogo del código de activación** (`showVerifyCodeDialog`, layout `dialog_verify_code.xml`) con «Verificar» y «Reenviar». «Verificar» envía correo + código + la contraseña que está en memoria (como dice la especificación) y, si va bien, guarda la sesión (recordada) y abre `MainActivity` limpiando la pila. El diálogo no se cierra solo al fallar, para poder corregir el código. |
| `MainActivity` | Aviso «Sin conexión · datos de las HH:MM» (`tvOfflineBanner` + `NetworkCallback`). Al abrir sincroniza (`syncNow`), pide `POST_NOTIFICATIONS` (Android 13+), programa el `JobService` periódico (`JobUtils.schedulePeriodicSync`) y recarga el fragment visible al sincronizar (interfaz nueva `Refreshable`). Navegación de 4 pestañas conservada. |
| `ExpensesFragment`, `GroupsFragment`, `HomeFragment`, `ProfileFragment` | Reescritos con datos reales: leen de SQLite a través de repositorios. Inicio con selector de mes, total, gráfico propio (`DonutChartView`) y deudas; Gastos con `SwipeRefreshLayout`, búsqueda y filtros; Grupos con crear/unirse y saldo; Perfil con nombre/foto, preferencias de notificaciones, tema claro/oscuro/sistema, última sincronización, «Sincronizar ahora» y cerrar sesión. |
| `ExpenseFormActivity` | Se conservó tu selector de fecha (`DatePickerDialog`) y validación. Se añadió: modo **editar** (`EXTRA_EXPENSE_ID`), selector Personal/Compartido con grupo, pagador, participantes y **3 tipos de reparto** (iguales, exactos, porcentajes) con la parte de cada uno en directo, y foto del ticket (cámara o galería con `PhotoPicker`). Guardar requiere conexión. |
| `GroupFormActivity` | Se conservó tu imagen del grupo (cámara/galería) y validación (nombre 2–40, tipo). Se añadió guardar/editar contra el backend (`GroupRepository.saveGroup`). |
| `ExpenseDetailActivity` y `GroupDetailActivity` | Reescritos: detalle completo, reparto, foto del ticket, compartir texto y foto, editar, borrar, liquidaciones, deudas simplificadas, invitar (código/QR/enlace), compartir resumen. |
| Layouts de esas pantallas | Actualizados para los nuevos elementos (filtros, reparto, perfil, etc.). |

### Recursos y configuración que se tocaron

| Archivo | Cambio |
|---|---|
| `res/values/strings.xml` | Ampliado por secciones con comentarios `<!-- Fxx -->` (F01.7, F02, F03/F12, F16, F17, F11, F04, F05, F06/F09/F14, F06/F09, F07/F10/F13, F08…). Tus textos se conservaron. |
| `res/values/styles.xml`, `colors.xml`, `themes.xml` | Tema **Material3 DayNight** (`Theme.Material3.DayNight.NoActionBar`). **Colores oscuros en `res/values-night/colors.xml`** con los mismos nombres (`white` es el color de fondo y por eso en oscuro es oscuro). **`on_primary`** es blanco siempre: se usa para texto/iconos **sobre el verde principal**. `danger` para borrar y saldos negativos. Estilos nuevos `Widget.ClearAccounts.Button.Text`, `List.*`, `ScreenTitle`, `SectionTitle`, `ShapeAppearance.ClearAccounts.Rounded/Circle`. |
| `AndroidManifest.xml` | Permisos nuevos: `ACCESS_LOCAL_NETWORK` (Android 17), `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`. Servicio `SyncJobService` (`BIND_JOB_SERVICE`). `JoinLinkActivity` con el esquema `clearaccounts://join/123456`. `CaptureActivity` de ZXing en vertical. |
| `res/xml/file_paths.xml` | Añadido `cache-path` `shared/` para compartir copias de imágenes (F15), además de `camera/`. |
| `session/SessionManager` | **Ahora persiste el token cifrado** en `SharedPreferences` (`session_prefs`, clave `encrypted_token`) si se marcó «Mantener sesión». El cifrado lo hace `TokenCipher` con AES/GCM y una clave del Android Keystore. Sin la casilla, el token solo vive en memoria. |
| `SessionManager` / `domain/Money` | No se rompió tu API pública: `startSession(token, userId, remember)` y `Money` siguen disponibles con tests. |

## 2. Clases nuevas que puedes reutilizar (no las dupliques)

Rutas relativas a `app/src/main/java/es/upm/clearaccounts/`:

- **Repositorios** (`data/repository/`): `AuthRepository`, `SyncRepository` (+ `SyncResult`),
  `ExpenseRepository` (+ `ExpenseRow`, `ExpenseFilter`, `ExpenseDetail`, `MonthSummary`),
  `GroupRepository` (+ `GroupRow`, `GroupDetail`), `UserRepository`, `ImageRepository`,
  `AppExecutors` y `RepositoryCallback<T>`. Recuerda: `AppExecutors.get().io()` para segundo
  plano y el callback llega al hilo principal.
- **Utilidades** (`util/`): `PhotoPicker` (cámara y galería con `registerForActivityResult`),
  `ShareUtils` (`shareText`, `shareImage`, `copyToShared`), `NetworkUtils`
  (`isOnline`, `isLocalBackend`, `needsLocalNetworkPermission`), `Labels` (nombres de enums
  en español desde `strings.xml`), `DateUtils` (fechas y meses en español), `InviteCodes`
  (validar/extraer código y construir el enlace), `Settings` (preferencias y tema).
- **Dominio** (`domain/`): `Money`, `SplitCalculator`, `BalanceCalculator` (Java puro, con
  tests JUnit).
- **Vistas**: `view/DonutChartView`, `Refreshable` (interfaz para que `MainActivity` recargue
  el fragment visible).

## 3. Convenciones que debes seguir

1. **Leer SIEMPRE de SQLite a través de los repositorios.** Las Activities y Fragments nunca
   llaman a Retrofit ni escriben SQL; nunca usan `ClearAccountsDbHelper`/DAOs directamente.
2. **Las escrituras (crear, editar, borrar) requieren conexión.** Si no hay red, desactiva el
   botón y explica por qué con un texto de `strings.xml` (no lo intentes en local).
3. **Todos los textos visibles en `res/values/strings.xml`**, agrupados bajo un comentario
   `<!-- Fxx -->`. Nada de texto en el Java ni en el XML de layout.
4. **Colores:** sobre el verde principal (`login_primary`) usa **`on_primary`** para texto e
   iconos; **nunca `@color/white` como color de texto** (en modo oscuro `white` es el fondo y
   el texto desaparecería). Para texto normal, `text_body`, `login_text` o `login_secondary`.
5. **Dinero en céntimos (`long`)** con `Money`; nada de `double`/`float`. Usa
   `SplitCalculator` y `BalanceCalculator` en vez de recalcular.
6. **Imágenes** descargadas con `ImageLoader.load(ruta, imageView, placeholder)`; en
   `getView()` solo se pide, nunca se descarga.
7. No añadas dependencias sin preguntar. Las actuales aprobadas: Retrofit 3 + Gson,
   SwipeRefreshLayout 1.1.0 y ZXing (`com.journeyapps:zxing-android-embedded` 4.3.0).
8. Comentarios en español, nombres en inglés, `findViewById` y lambdas.

## 4. Cómo ponerte al día

```powershell
git fetch origin
# dev/marcos ya está fusionada en main (PR #6, #7 y #8, 17/12):
git switch dev/chrysler
git merge origin/main
```

Si hay conflictos en archivos que Marcos reescribió (fragmentos, detalle, layouts), lo normal
es quedarse con la versión de `main` y volver a aplicar encima solo tu cambio concreto.

- **`local.properties`**: la app apunta **por defecto al servidor** (`clearaccounts.backend=prod`).
  Para usar tu backend local pon `clearaccounts.backend=local` (emulador: `http://10.0.2.2:8080/`).
  En móvil real por USB: `clearaccounts.backend=local`, `clearaccounts.apiBaseUrl=http://localhost:8080/`
  y `adb reverse tcp:8080 tcp:8080`.
- **Backend en local** (Docker Desktop abierto):
  ```powershell
  cd backend
  Copy-Item .env.example .env    # rellena DB_PASSWORD y JWT_SECRET
  docker compose up -d --build
  ```
  El código del registro llega a Mailpit: <http://localhost:8025>.
- En **Android 17**, acepta el permiso de red local («dispositivos cercanos»).
- Si Gradle falla por el JRE de VS Code en tu PC, mira el apartado 3.2 de
  `docs/estado-del-proyecto.md`.

## 5. Qué está sin probar y en qué puedes ayudar

Todo lo que hizo Marcos el 16–17/12 está implementado, pero no todo se probó en el emulador.
**Tu mejor ayuda ahora** es probar en tu móvil real (Android, con `adb reverse`) y avisar de
lo que falle:

- **Cámara y QR:** hacer la foto del ticket, subirla y verla en la lista y el detalle;
  escanear el QR de invitación con la cámara (ZXing); foto de grupo y de perfil.
- **Editar y borrar:** editar y borrar un gasto; editar un grupo y su imagen; cambiar nombre
  y foto en Perfil.
- **Compartidos:** crear un gasto compartido desde la interfaz y probar los repartos exactos
  y por porcentajes; unirse a un grupo escribiendo el código; notificación de liquidación.
- **Resto:** filtros y búsqueda en Gastos, navegación de meses en Inicio, deslizar para
  sincronizar, cerrar sesión, girar la pantalla en los formularios.

Puedes probar sin tocar `dev/marcos`: hazlo en el emulador de tu PC con el backend local. Si
encuentras un fallo, dilo en el grupo con los pasos y (si puedes) con la clase implicada.

## 6. Aviso

**No reescribas lo que ya funciona.** Las pantallas de `main` están conectadas a los
repositorios y al backend, y probadas en el emulador contra el backend local (registro con
código, «Mantener sesión», listas con imágenes, detalle, compartir texto, grupo, invitación,
gasto compartido, notificación al forzar el JobService, deudas, pago, modo avión y modo
oscuro). Si quieres cambiar algo de eso, primero entiende el flujo (lee el Javadoc de la
clase, `docs/arquitectura.md` §5 y `docs/estado-del-proyecto.md`) y coméntalo con Marcos o en
el grupo. Antes de la entrega (17/12 a las 23:59) es mejor **probar y reportar** que refactorizar.

## 6.1 Backend desplegado en el servidor (B08, 17/12)

- El backend está en **https://api-clearaccounts.marcoszhou.dev** (prueba: `/api/health`). Llega por Cloudflare
  Tunnel → Nginx → contenedor `clearaccounts-backend`, en el servidor de Marcos.
- **La app apunta aquí por defecto** (`clearaccounts.backend=prod` en `local.properties`);
  para volver al backend local, `clearaccounts.backend=local`. Si haces una build pública,
  comprueba que no lleve una URL local.
- La **última release** de GitHub (v1.2) trae el APK listo para instalar (build debug con la URL de
  producción).
- El registro allí manda el código por **correo real** (Gmail), no por Mailpit.
- Archivos del despliegue: `backend/docker-compose.prod.yml` (compose del servidor),
  `application.yml` (variables SMTP con autenticación; en local no cambia nada) y
  `backend/.env.example` (sección «Producción»). Detalle en `docs/backend-guia.md` §9.
- En la app solo cambió `app/build.gradle.kts` (selector `clearaccounts.backend`, PR #8).

## 6.2 Si quieres cambiar o probar el backend

Puedes cambiar el backend y probarlo **en tu ordenador** sin afectar al servidor:

1. `cd backend`, copia `.env.example` a `.env` (pon `DB_PASSWORD` y `JWT_SECRET`) y
   `docker compose up -d --build`. Es el **modo desarrollo**: Mailpit para los correos
   (`http://localhost:8025`), Swagger encendido y una BD que puedes borrar con
   `docker compose down -v`.
2. Pon `clearaccounts.backend=local` en tu `local.properties` para que la app use tu backend
   (emulador: `http://10.0.2.2:8080/`; en móvil por USB: `adb reverse tcp:8080 tcp:8080` y
   `clearaccounts.apiBaseUrl=http://localhost:8080/`).
3. Tras cambiar código Java del backend: `docker compose up -d --build backend` y
   `.\mvnw.cmd test` antes de abrir el PR.
4. El **servidor** (`docker-compose.prod.yml`, modo producción) **solo lo actualiza Marcos**
   tras fusionar en `main`. Tú no tienes que desplegar nada.

Reglas para que el servidor no se rompa al desplegar tu cambio (ya tiene datos reales):

- Columnas nuevas en una entidad: que admitan `null` o tengan valor por defecto.
- No renombres, no borres ni cambies el tipo de una columna sin hablarlo con Marcos.
- Variable de entorno nueva: añádela también en `.env.example` y en `docker-compose.prod.yml`.
- No cambies el entorno por defecto de la app (`prod`) ni `network_security_config.xml`.

Todo explicado con una tabla de desarrollo frente a producción en `docs/backend-guia.md` §9.1.

## 6.3 Cambios en la pantalla de grupo e Inicio (F22–F26)

Marcos ha cambiado en `dev/marcos` (17/12; pendiente de probar y del PR a `main`) la pantalla de
un grupo y una parte de Inicio:

- `GroupDetailActivity` pasa a tener **pestañas** (Gastos · Saldos · Pagos) y un icono «i»
  que abre `GroupInfoActivity` (miembros con su foto, invitar, compartir resumen y editar).
- Saldos **por persona** (lo que debes o te debe cada uno) con historial entre los dos,
  historial de pagos del grupo y borrar un pago propio.
- Inicio muestra con quién tienes deudas y los últimos pagos.

**No toques** `GroupDetailActivity`, `header_group_detail.xml`, `activity_group_detail.xml`,
`HomeFragment`/`fragment_home.xml` ni `BalanceCalculator` hasta que se fusione, para no tener
conflictos. Sin cambios en el backend. Detalle en
[`F22-F26-grupo-saldos-pagos.md`](F22-F26-grupo-saldos-pagos.md).

**F27 (tu pantalla de registro):** el círculo «+» de la foto de `activity_register.xml` por
fin funciona: se elige con cámara o galería, se ve en el círculo y se sube después de
confirmar el código (antes no había sesión para subirla). Se conserva tu diseño; no toques
`RegisterActivity` ni `activity_register.xml` hasta que se fusione. Detalle en
[`F27-foto-en-registro.md`](F27-foto-en-registro.md).

**F28, B09 y F29 (tu formulario de grupo y el backend):** `GroupFormActivity` en modo edición
tendrá sus propios textos («Editar grupo», «Guardar cambios») y se podrá quitar la foto del
grupo. Además, el creador podrá nombrar un **copropietario** que también edita el grupo: eso
toca el backend (`ExpenseGroup`, `GroupService`, endpoint nuevo), el modelo `Group`, SQLite
(versión 2) y `GroupInfoActivity`. No toques esos archivos hasta que se fusione. Detalle en
[`F28-B09-F29-editar-grupo-y-copropietario.md`](F28-B09-F29-editar-grupo-y-copropietario.md).

## 7. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Primera versión: cambios de `dev/marcos` que afectan a la rama de chrysler, clases reutilizables, convenciones y tareas de prueba | Marcos (con IA) |
| 2026-12-17 | §6.1: backend desplegado en el servidor (B08); la app sigue en local | Marcos (con IA) |
| 2026-12-17 | §6.2: cómo cambiar y probar el backend en local (desarrollo frente a producción) y reglas para no romper el servidor | Marcos (con IA) |
| 2026-12-17 | §3/§6.1/§6.2: la app apunta por defecto al servidor (`clearaccounts.backend=prod`; `local` para el backend del PC) y release v1.0 con APK | Marcos (con IA) |
| 2026-12-17 | §4: `dev/marcos` ya está en `main`; §6.1: arreglado un párrafo que se había roto (archivos del despliegue) | Marcos (con IA) |
| 2026-12-17 | §6.3: aviso de F22–F26 (pestañas del grupo, saldos por persona, historial de pagos, Inicio) y archivos que no hay que tocar | Marcos (con IA) |
| 2026-12-17 | §6.3: F27, la foto del registro se sube tras confirmar el código | Marcos (con IA) |
| 2026-12-17 | §6.3: F22–F26 ya están hechas en `dev/marcos` | Marcos (con IA) |
| 2026-12-17 | §6.3: aviso de F28, B09 y F29 (formulario de grupo, copropietario) y archivos que no hay que tocar | Marcos (con IA) |
| 2026-12-17 | §6.1: la última release es la v1.1 | Marcos (con IA) |
| 2026-12-17 | §6.1: la última release es la v1.2 (nuevo icono) | Marcos (con IA) |
