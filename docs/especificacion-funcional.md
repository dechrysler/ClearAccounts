# Especificación funcional — ClearAccounts

> **Documento vivo.** Describe lo que la app debe hacer *ahora*. Si durante el desarrollo cambiáis una decisión (por ejemplo, al hacer el backend), se actualiza este documento **en el mismo commit** que el código y se apunta en el [historial](#13-historial-de-cambios). Lo marcado como **PENDIENTE** aún no está decidido: no se implementa hasta decidirlo.

| | |
|---|---|
| Asignatura | Programming for Mobile Devices · UPM · curso 2026-27 |
| Equipo | Grupo 08: Marcos (`dev/marcos`), chrysler (`dev/chrysler`), ivan (`dev/ivan`) |
| Entrega | Jueves 17/12/2026, 23:59 (Moodle): ZIP con el contenido de `app/src/main` + presentación |
| Defensa | Viernes 18/12/2026, 12:15, Hemiciclo 1003 (estar a las 12:00; ≤ 10 min con demo) |
| Nota | 80 % prototipo + 20 % defensa; mínimo 5 en cada parte |
| Relacionados | [Estado del proyecto](estado-del-proyecto.md) · [Arquitectura](arquitectura.md) · [Modelo de datos y API](modelo-datos-y-api.md) · [Git y agentes](git-y-agentes.md) |

## 1. Visión

ClearAccounts es una app Android para **registrar gastos personales** y **dividir gastos compartidos** con amigos, pareja, compañeros de piso o de viaje. Cada usuario tiene una cuenta en nuestro servidor; los gastos de un grupo se sincronizan entre los móviles de sus miembros y la app avisa con notificaciones de las novedades. Sin conexión se puede consultar todo lo descargado.

No es un producto final: el objetivo es cubrir la rúbrica con código sencillo que el equipo sepa explicar en la defensa.

**Fuera de alcance:** presupuestos y límites de gasto, varias monedas (todo en euros), OCR de tickets, bancos o pagos reales, crear o editar sin conexión, notificaciones push en tiempo real (FCM), salir de un grupo o borrarlo, varias cuentas en el mismo móvil, versión para tablet.

## 2. Requisitos de la asignatura y cómo los cubrimos

Texto oficial de Moodle («Requisitos mínimos para el proyecto»). De los opcionales cuentan como máximo 5 puntos.

| Requisito (Moodle) | Puntos | Cómo lo cubrimos | Funcionalidad |
|---|---|---|---|
| Tarea en segundo plano que se comunica con una API (servidor remoto) | mínimo | Repositorios que llaman a nuestro backend con Retrofit dentro de un `ExecutorService`; sincronización `GET /api/sync` | F03, F11 |
| Custom list view con información descargada del servidor (con multimedia) | mínimo | `ListView` + `BaseAdapter` propio; cada fila lleva una imagen descargada del servidor (ticket, icono de categoría o imagen del grupo) | F04, F07, F10 |
| Actividad o fragmento secundario con información extendida de un elemento de la lista | mínimo | `ExpenseDetailActivity` (y `GroupDetailActivity`) | F05, F10 |
| Uso de notificaciones | mínimo | Avisos de nuevos gastos compartidos y de liquidaciones al sincronizar | F11 |
| Capacidad de compartir datos de texto | mínimo | Compartir un gasto, el resumen de deudas de un grupo y el código de invitación (`ACTION_SEND`) | F05, F07, F10 |
| Login con opción (check) para mantener la sesión | 1 | `LoginActivity` con la casilla «Mantener sesión iniciada»; token cifrado con Android Keystore | F02 |
| Navegación offline con SQLite | 2 | Toda la interfaz lee de SQLite; las imágenes se guardan en disco | F03, F12 |
| Actualizaciones automáticas desde el servidor con un JobService | 2 | `SyncJobService` periódico (cada 15 min) + «Sincronizar ahora» | F11 |
| Compartir contenido multimedia | 1 | Compartir la foto del ticket con `FileProvider` | F15 |
| Sensor adicional (cámara, GPS…) | 2 | Cámara para fotografiar el ticket (y para escanear el QR de invitación) | F14, F18 |
| Edición e inserción de datos | 1 | Crear, editar y borrar gastos y grupos; registrar liquidaciones | F06, F08, F09, F13 |
| Uso de fragments | 1 | `MainActivity` con 4 fragments y barra de navegación inferior | F01 |

Con Login (1) + Inserción/edición (1) + Fragments (1) + SQLite (2) ya se llega a los 5 puntos de opcionales; JobService, cámara y compartir multimedia dan margen por si algún apartado puntúa parcialmente.

## 3. Conceptos

- **Gasto personal**: solo lo ve su creador, que es quien lo paga. Cuenta entero como gasto suyo.
- **Grupo**: usuarios que comparten gastos (tipo: viaje, pareja, casa, amigos u otro). Tiene un **código de invitación** de 6 dígitos.
- **Gasto compartido**: gasto de un grupo. Lo paga un miembro (**pagador**) y se reparte entre uno o varios miembros (**participantes**). La **parte** de cada participante es lo que le corresponde.
- **Liquidación**: pago entre dos miembros para saldar deudas («Pablo le ha pagado 30 € a Ana»). No es un gasto.
- **Saldo** de un miembro en un grupo: positivo = le deben dinero; negativo = debe dinero.
- **Deudas simplificadas**: el mínimo de pagos para que todos los saldos queden a cero.
- **Sincronización**: descargar los cambios del servidor a la base de datos local (SQLite).

## 4. Pantallas

7 Activities, 4 Fragments y 3 diálogos. Todos los textos en `strings.xml` (español). Con F22–F26 (§4.10) se añaden 2 Activities (`GroupInfoActivity` y `PairHistoryActivity`) y 3 Fragments (las pestañas del detalle de grupo).

### 4.1 LoginActivity (pantalla de inicio) — F02
- Campos: correo, contraseña, casilla **«Mantener sesión iniciada»**, botón «Iniciar sesión» y enlace «Crear una cuenta» → RegisterActivity.
- Al abrir la app: si hay una sesión guardada, pasa directamente a MainActivity sin mostrar el formulario.
- Errores: campos vacíos o correo con formato incorrecto (marcados en el propio campo), credenciales incorrectas (401) y sin conexión.
- Tras iniciar sesión: sincronización completa y MainActivity.

### 4.2 RegisterActivity — F02
- Campos: nombre, correo, contraseña, repetir contraseña y foto de perfil opcional (cámara o galería).
- Validación: nombre de 2 a 40 caracteres, correo válido, contraseña de 8 caracteres o más y contraseñas iguales. Correo ya registrado → error 409.
- Tras pulsar «Registrarse», se abre la pantalla/diálogo de **introducir el código** de 6 dígitos que llega por correo (caduca a los 5 minutos, 5 intentos, botón «Reenviar código»). La cuenta se crea al introducir el código correcto y entonces la sesión queda iniciada y guardada (como si se marcara la casilla) y se abre MainActivity.
- Al confirmar el código, la app envía **también la contraseña** que se escribió en el formulario (el servidor comprueba que es la del registro: así nadie puede «colar» su contraseña registrando antes el mismo correo). La app la mantiene solo en memoria entre las dos pantallas (lo más sencillo: pedir el código en un diálogo de la propia RegisterActivity, que ya tiene la contraseña en su campo), **sin guardarla** en `SharedPreferences` ni en SQLite. Si el servidor responde `REGISTRATION_MISMATCH`, se vuelve al formulario de registro.
- «Reenviar código»: hay que esperar **60 s** desde el último correo (si no, el servidor responde 429 con los segundos que faltan; la app puede desactivar el botón con una cuenta atrás) y se puede pulsar **como máximo 3 veces**; después hay que volver a registrarse. Reenviar no devuelve los intentos ya gastados.
- «Repetir contraseña» se comprueba solo en la app (el servidor no la recibe).
- **Foto de perfil (F27, decidido el 17/12/2026):** es opcional. Al pulsar el círculo se elige con la cámara o la galería y se ve en el círculo. Como subir imágenes necesita sesión, la foto se sube **después** de confirmar el código: `POST /api/images` y `PUT /api/me` con su ruta, y entonces se abre MainActivity. Si la subida falla, la cuenta ya está creada: se entra igual y se avisa de que se puede poner desde Perfil. Sin cambios en el backend.

### 4.3 MainActivity — F01 (y F11)
- `BottomNavigationView` con 4 pestañas (Inicio, Gastos, Grupos, Perfil) y un `FragmentContainerView`; cambia de fragment con `replace`.
- Botón flotante «+» en Inicio y Gastos → ExpenseFormActivity (nuevo gasto).
- Al arrancar (F11): pide el permiso de notificaciones (Android 13+), programa el JobService periódico y lanza una sincronización.
- Si no hay conexión, muestra el aviso «Sin conexión · datos de las HH:MM».

### 4.4 HomeFragment (Inicio) — F16, F26
- Selector de mes (‹ Diciembre 2026 ›).
- **Mi gasto del mes** (ver 6.4).
- Gráfico circular por categoría con leyenda (vista propia dibujada con `Canvas`, sin librerías).
- Resumen de deudas de todos los grupos: «Te deben X € · Debes Y €».
- **Con quién** (F26): una fila por persona y grupo con saldo distinto de cero, según el saldo entre dos de 6.5 («Ana te debe 20 € · Viaje a Sevilla», «Le debes 5 € a Pablo · Piso»), de mayor a menor importe → historial entre los dos (PairHistoryActivity). No depende del mes elegido.
- **Últimos pagos** (F26): las 5 liquidaciones más recientes en las que pago o cobro, con su grupo → pestaña Pagos de ese grupo.
- Últimos 5 movimientos del mes (misma fila que la lista de Gastos) → ExpenseDetailActivity.

### 4.5 ExpensesFragment (Gastos) — F04
- Historial de mis gastos personales y de los gastos compartidos en los que participo.
- Búsqueda por concepto; filtros por mes, categoría y tipo (todos / personales / compartidos).
- `ListView` personalizado. Cada fila: imagen (miniatura del ticket o, si no hay, icono de la categoría, ambas descargadas del servidor), concepto, fecha, categoría o nombre del grupo, e importe (en los compartidos, mi parte y debajo «de X €»).
- Deslizar hacia abajo → sincronizar. Pulsar una fila → ExpenseDetailActivity.

### 4.6 ExpenseDetailActivity — F05
- Muestra importe, concepto, categoría, fecha, método de pago, tipo, grupo, pagador, creador, descripción, foto del ticket y, si es compartido, el reparto (participante y parte).
- Acciones: **Compartir** (texto, ver 6.10), **Compartir foto** (si hay ticket, F15), **Editar** y **Borrar** (solo el creador y con conexión; borrar pide confirmación).

### 4.7 ExpenseFormActivity (crear / editar) — F06, F09, F14
- Selector **Personal / Compartido**. Al editar no se puede cambiar el tipo ni el grupo.
- Campos comunes: importe, concepto, categoría, fecha (`DatePickerDialog`, por defecto hoy), método de pago, descripción y foto del ticket (hacer foto, elegir de la galería o quitarla).
- Si es compartido (F09): grupo (ya elegido si se viene de un grupo), pagador (por defecto yo), participantes (por defecto todos los miembros) y tipo de reparto: **partes iguales**, **importes exactos** o **porcentajes**. Se ve en directo la parte de cada uno y, si no cuadra, «Faltan / Sobran X €».
- Guardar necesita conexión (sin ella, el botón está desactivado y se explica por qué). Al guardar: sube la foto, envía el gasto y vuelve atrás.

### 4.8 GroupsFragment (Grupos) — F07
- `ListView` personalizado. Cada fila: imagen del grupo (descargada del servidor), nombre, número de miembros y mi saldo en ese grupo (verde si me deben, rojo si debo).
- Botones: **Crear grupo** → GroupFormActivity; **Unirse** → diálogo JoinGroup.
- Pulsar una fila → GroupDetailActivity.

### 4.9 GroupFormActivity (crear / editar) — F08
- Imagen del grupo **opcional** (cámara o galería; se puede **quitar**, F28), nombre (2–40 caracteres) y tipo (Viaje, Pareja, Casa, Amigos, Otro).
- **En edición** (creador o copropietario, F28/F29) el formulario tiene sus propios textos: título «Editar grupo» y botón «Guardar cambios» (al crear: «Nuevo grupo» y «Crear grupo»). El código de invitación, el QR y el enlace están en la información del grupo (§4.10.1).

### 4.10 GroupDetailActivity — F10, F13, F22–F25
> **F22–F26, decidido y programado el 17/12/2026** (encargo en [`tareas/F22-F26-grupo-saldos-pagos.md`](tareas/F22-F26-grupo-saldos-pagos.md)), en `dev/marcos` y pendiente de probar en el dispositivo. Antes, la pantalla era una sola lista: cabecera (imagen, saldo, deudas simplificadas y botones Añadir gasto, Registrar pago, Invitar, Compartir resumen y Editar) y los gastos del grupo sin filtros.

- **Barra superior** (`MaterialToolbar`): nombre del grupo, flecha atrás e icono **«i»** → GroupInfoActivity (§4.10.1).
- **Cabecera**: imagen, «N miembros · X € en total», **mi saldo** y los botones **Añadir gasto** (formulario en modo compartido con este grupo) y **Registrar pago**.
- **Pestañas** (`TabLayout`; cada una es un Fragment que se cambia con `replace`):
  - **Gastos** (F22, F23): `ListView` personalizado (icono de categoría o ticket, concepto, «Pagado por X» e importe) → ExpenseDetailActivity. Filtros: búsqueda por concepto, mes, categoría y **pagado por** (todos, yo o cada miembro).
  - **Saldos** (F24): arriba, **Pagos sugeridos** (las deudas simplificadas de 6.5, «Ana → Pablo · 20,00 €»; pulsar uno en el que participo abre el diálogo de liquidación ya relleno). Debajo, una fila **por cada otro miembro** con el saldo entre los dos (6.5): «Te debe X €» (verde), «Le debes X €» (rojo) o «Estáis en paz». Filtro: **Todos · Te deben · Debes · En paz**. Pulsar una persona → PairHistoryActivity (§4.10.2).
  - **Pagos** (F25): historial de **todas las liquidaciones del grupo** («Ana → Pablo», fecha, nota e importe), de la más reciente a la más antigua, con un filtro sencillo por persona (todos, yo o cada miembro). Es de consulta; con **pulsación larga** se borra un pago propio (6.6).
- Se puede abrir directamente en una pestaña (lo usan los «Últimos pagos» de Inicio).

### 4.10.1 GroupInfoActivity — F22
- Imagen, nombre, tipo y «N miembros · X € en total».
- **Miembros**: la **foto de perfil** de cada uno (descargada con `ImageLoader`, se ve también sin conexión; si no tiene, el icono de persona) y su nombre («Tú» para mí), marcando al creador. Las filas de saldos por persona (pestaña Saldos e Inicio) llevan la misma foto.
- Código de invitación y botones **Invitar** (código / QR / enlace), **Compartir resumen** (texto, 6.10) y **Editar grupo** (creador o copropietario; abre GroupFormActivity). Salen del detalle del grupo.
- **Copropietario (F29):** el miembro nombrado lleva la marca «Copropietario». Solo **el creador**, al pulsar la fila de otro miembro, puede «Nombrar copropietario» (sustituye al anterior si lo había) o «Quitar como copropietario». Necesita conexión. Ver 6.7.

### 4.10.2 PairHistoryActivity (historial entre dos) — F24, F25
- Título «Tú y Ana» y el saldo entre los dos en grande («Ana te debe 20,00 €»).
- Botón **Registrar pago** (con conexión): abre el diálogo de liquidación relleno con quién paga a quién y el importe que deja el saldo a cero.
- Lista por fecha (más reciente primero) de **los gastos que crearon la deuda** (pagados por uno con parte del otro; «Cena · Pagó Ana · tu parte 15,00 €») y **los pagos entre los dos**, con el importe con el **signo con que cuenta en el saldo**, así la suma de la lista es el saldo: un gasto que pagaste tú con parte del otro suma (+), uno que pagó el otro con parte tuya resta (−), un pago tuyo al otro suma (+, reduce lo que debes) y un pago del otro a ti resta (−, reduce lo que te debe). Pulsar un gasto → ExpenseDetailActivity; pulsación larga en un pago propio → borrarlo (6.6).

### 4.11 ProfileFragment (Perfil) — F17
- Foto, nombre y correo (se pueden cambiar el nombre y la foto).
- Preferencias de notificaciones: interruptores para gastos compartidos y liquidaciones.
- Última sincronización y botón **Sincronizar ahora**.
- **Cerrar sesión** (con confirmación): borra la sesión y todos los datos locales.

### 4.12 Diálogos
- **JoinGroupDialog** (F07, F18): campo para el código de 6 dígitos y botón «Escanear QR». Si ya soy miembro, abre el grupo sin error.
- **SettlementDialog** (F13): quién paga, quién recibe, importe y fecha. Uno de los dos tengo que ser yo.
- **QrDialog** (F18): muestra el QR con el código del grupo.

## 5. Navegación

```text
LoginActivity ──► RegisterActivity
     │                  │
     └────────┬─────────┘
              ▼
MainActivity  [ Inicio | Gastos | Grupos | Perfil ]
   ├─ Inicio / Gastos ──► ExpenseDetailActivity ──► ExpenseFormActivity (editar)
   ├─ Inicio / Gastos (+) ──► ExpenseFormActivity (nuevo)
   ├─ Grupos ──► GroupDetailActivity [ Gastos | Saldos | Pagos ]   (F22)
   │                 ├─ Gastos ──► ExpenseDetailActivity
   │                 ├─ Saldos ──► PairHistoryActivity ──► ExpenseDetailActivity · SettlementDialog
   │                 ├──► ExpenseFormActivity (nuevo gasto compartido)
   │                 ├──► SettlementDialog
   │                 └─ «i» ──► GroupInfoActivity ──► GroupFormActivity (editar) · QrDialog
   ├─ Inicio (Con quién) ──► PairHistoryActivity · (Últimos pagos) ──► GroupDetailActivity [Pagos]
   ├─ Grupos ──► GroupFormActivity (nuevo) · JoinGroupDialog ──► escáner QR
   └─ Perfil ──► Cerrar sesión ──► LoginActivity
Notificación ──► ExpenseDetailActivity o GroupDetailActivity
Enlace de invitación (F19) ──► unirse al grupo
```

## 6. Reglas de negocio

### 6.1 Dinero
- Todo en euros. Los importes se guardan y se envían como **céntimos en un `long`** (`amountCents`). **Nunca `double` ni `float`.**
- Se muestran en formato español con `NumberFormat.getCurrencyInstance(new Locale("es", "ES"))` → «1.234,56 €».
- Importe válido: de 0,01 € a 999.999,99 €.

### 6.2 Quién ve qué
- Un gasto personal solo lo ve su creador.
- Los gastos compartidos, las liquidaciones y los miembros de un grupo los ven todos sus miembros.

### 6.3 Reparto de un gasto compartido (F09)
Lo calcula la app (`SplitCalculator`, con tests JUnit) y el servidor solo comprueba que cuadra. Los participantes se ordenan por id de usuario ascendente.

- **Partes iguales (`EQUAL`)**: cada uno paga `total / n` céntimos; los `total % n` céntimos que sobran se dan, de uno en uno, a los primeros participantes.
  - 100,00 € entre 3 → 33,34 · 33,33 · 33,33.
- **Importes exactos (`EXACT`)**: se escribe la parte de cada uno; tienen que sumar exactamente el total o no se puede guardar.
  - 50,00 € → 20,00 · 30,00.
- **Porcentajes (`PERCENT`)**: se escriben con hasta 2 decimales y deben sumar 100 %. Se guardan en puntos básicos (`percentBp`, 100 % = 10000). Cada parte es `floor(total × bp / 10000)`; los céntimos que faltan se dan a quien tenga el mayor resto decimal (si empatan, al id menor).
  - 10,00 € con 33,33 % · 33,33 % · 33,34 % → 3,33 · 3,33 · 3,34.
- El pagador no tiene por qué ser participante (por ejemplo, un regalo para otros).

### 6.4 Mi gasto del mes
`mi gasto = Σ gastos personales del mes + Σ mi parte de los gastos compartidos del mes` (según la fecha del gasto). Lo que adelanto por otros **no** cuenta y las liquidaciones **no** son gastos.

Ejemplo: cena de 120 € entre 4 que pago yo → mi gasto es 30 €; los otros 90 € son deudas a mi favor.

### 6.5 Saldos y deudas simplificadas (F10)
Lo calcula la app con los datos locales (`BalanceCalculator`, con tests JUnit); así funciona sin conexión.
- Saldo de cada miembro: `lo que ha pagado − la suma de sus partes + liquidaciones que ha pagado − liquidaciones que ha recibido`.
- Simplificación: mientras queden saldos distintos de cero, quien más debe le paga `min(deuda, crédito)` a quien más le deben (si empatan, id menor primero). Salen como mucho n − 1 pagos.
- Ejemplo: A paga 90 € a repartir entre A, B y C; B paga 30 € a repartir entre B y C. Saldos: A +60, B −15, C −45 → **C paga 45 € a A** y **B paga 15 € a A**.

**Saldo entre dos personas (F24, F26; decidido el 17/12/2026).** Es lo que se ve en la pestaña Saldos, en el historial entre dos y en Inicio: la deuda **directa** entre yo y otro miembro X, sin simplificar. Lo calcula `BalanceCalculator.pairwise` (con tests JUnit):

`saldo con X = (partes de X en gastos que pagué yo) − (mis partes en gastos que pagó X) + (pagos míos a X) − (pagos de X a mí)`

- Positivo: X me debe. Negativo: le debo a X. Cero: estamos en paz. Los gastos que pagó un tercero no cuentan entre X y yo.
- La suma de mis saldos con cada miembro es igual a mi saldo en el grupo, así que cuadra con la cabecera.
- Con el ejemplo anterior: desde A, B le debe 30 € y C le debe 30 €; desde B, le debe 30 € a A y C le debe 15 €; desde C, debe 30 € a A y 15 € a B.
- Puede no coincidir con los pagos sugeridos (en el ejemplo, la simplificación propone «C paga 45 € a A» y «B paga 15 € a A», aunque entre dos C le debe 30 € a A y 15 € a B): por eso se muestran las dos cosas, los pagos sugeridos para saldar todo el grupo con menos pagos y el saldo entre dos para saber con quién tienes cuentas y por qué.

### 6.6 Liquidaciones (F13)
- La registra cualquiera de los dos implicados (quien paga o quien cobra), sin que el otro la confirme. Cuenta al momento y al otro le llega una notificación.
- Importe mayor que 0; los dos tienen que ser miembros del grupo y distintos. Se puede registrar una cantidad distinta de la sugerida.
- Solo quien la registró puede borrarla. En la app (F25), con **pulsación larga** sobre el pago en la pestaña Pagos o en el historial entre dos, con conexión y confirmación (`DELETE /api/settlements/{id}`); al borrarla se recalculan los saldos.
- Historial (F25): todas las liquidaciones del grupo se pueden consultar en la pestaña Pagos, también sin conexión.

### 6.7 Permisos
| Acción | Quién |
|---|---|
| Ver y añadir gastos de un grupo | Cualquier miembro |
| Editar o borrar un gasto | Solo su creador |
| Editar un grupo (nombre, tipo, imagen) | El creador o el copropietario (F29) |
| Nombrar, cambiar o quitar el copropietario (como mucho uno por grupo, entre los miembros) | Solo el creador (F29) |
| Registrar una liquidación | Quien paga o quien cobra |
| Borrar una liquidación | Solo quien la registró |
| Unirse a un grupo | Cualquiera con el código |

### 6.8 Invitaciones (orden: código → QR → enlace)
- Cada grupo tiene un **código de 6 dígitos** (`000000`–`999999`), único, que genera el servidor y no cambia.
- **Código (F07, imprescindible)**: el creador lo comparte (por ejemplo, por WhatsApp con el texto de 6.10) y el otro lo escribe en «Unirse».
- **QR (F18)**: el QR contiene el mismo código y se escanea desde «Unirse» con la cámara. El escáner acepta tanto un QR con solo el código como un enlace que termine en el código.
- **Enlace (F19)**: la app acepta `clearaccounts://join/123456` (`JoinLinkActivity`; el esquema propio no lo hace pulsable en WhatsApp). Un `https://<servidor>/join/123456` pulsable necesita HTTPS, dominio y verificar App Links; queda **pendiente** para cuando se despliegue el backend (B08).
- Unirse a un grupo del que ya soy miembro no da error: simplemente lo abre.

### 6.9 Sincronización y modo sin conexión (F03, F11, F12)
- La interfaz **siempre lee de SQLite**. El servidor es la fuente de verdad y SQLite es una copia (caché).
- **Crear, editar y borrar requieren conexión.** Sin conexión, esos botones se desactivan y se explica por qué.
- Se sincroniza: al iniciar sesión (sincronización completa), al abrir la app, al deslizar hacia abajo en las listas, con **Sincronizar ahora** y con el **JobService** periódico (cada 15 min, el mínimo que permite Android).
- Las imágenes se guardan en disco al descargarlas, así se ven sin conexión.
- Prueba de aceptación: modo avión → cerrar la app del todo → abrirla → se ven las listas, los detalles y las imágenes.

### 6.10 Textos para compartir
- Gasto: «Cena restaurante · 48,00 € · 01/12/2026 · Restaurantes · Pagado por Ana (Viaje a Sevilla)».
- Resumen de un grupo: nombre, total gastado y lista de pagos sugeridos.
- Invitación: «Únete a mi grupo "Viaje a Sevilla" en ClearAccounts con el código 123456».

### 6.11 Notificaciones (F11)
| Tipo | Canal | Cuándo | Al pulsar |
|---|---|---|---|
| Nuevo gasto compartido | Gastos compartidos (importancia alta) | Al sincronizar llega un gasto de un grupo, creado por otro, en el que tengo parte | ExpenseDetailActivity |
| Liquidación | Liquidaciones (normal) | Al sincronizar llega una liquidación registrada por otro en la que pago o cobro | GroupDetailActivity |

- Ejemplo: «Ana ha añadido "Hotel" (240,00 €) en Viaje a Sevilla. Tu parte: 60,00 €».
- Cada tipo se puede desactivar en Perfil. Nunca se notifica lo que ha hecho uno mismo.
- Android 13+: hay que pedir el permiso `POST_NOTIFICATIONS`; si se deniega, la app funciona igual.

### 6.12 Presupuesto — descartado
El equipo decidió el 5/12/2026 no hacer presupuestos ni límites de gasto. Se mantiene el número de este apartado para no romper las referencias de los demás.

### 6.13 Sesión
- Con «Mantener sesión iniciada»: el token (nunca la contraseña) se guarda cifrado con Android Keystore y la próxima vez se entra directamente.
- Sin la casilla: el token solo vive en memoria; si se cierra la app del todo, hay que volver a iniciar sesión.
- Si el servidor responde 401 (token caducado o inválido), se cierra la sesión y se vuelve a Login.
- Cerrar sesión borra el token, la base de datos local, las imágenes guardadas y las notificaciones, y cancela los jobs.

### 6.14 Validaciones
| Campo | Regla |
|---|---|
| Importe | De 0,01 € a 999.999,99 €, máximo 2 decimales |
| Concepto | Obligatorio, 1–60 caracteres |
| Descripción | Opcional, máximo 300 caracteres |
| Fecha del gasto | Obligatoria y no futura |
| Categoría | Obligatoria |
| Método de pago | Efectivo, Tarjeta, Bizum, Transferencia u Otro (por defecto Tarjeta) |
| Gasto compartido | Grupo obligatorio; pagador miembro del grupo; al menos 1 participante; reparto que cuadre al céntimo |
| Nombre de grupo o de usuario | 2–40 caracteres |
| Contraseña | Mínimo 8 caracteres |
| Foto | JPEG, reducida a 1280 px como máximo por lado antes de subirla |

## 7. Datos de referencia
- **Categorías** (fijas; las sirve el servidor con su icono y su color): Alimentación, Restaurantes, Transporte, Ocio, Compras, Hogar, Salud, Suscripciones, Viajes, Otros.
- **Tipos de grupo**: Viaje, Pareja, Casa, Amigos, Otro.
- **Métodos de pago**: Efectivo, Tarjeta, Bizum, Transferencia, Otro.

## 8. Mapa de funcionalidades

Una funcionalidad = una petición al agente = un Pull Request. Usad el ID en las peticiones y en los commits («F04: …»). Las grandes se pueden partir en subtareas (F01.1, F01.2…).

| ID | Funcionalidad | Responsable | Estado | Depende de | Prioridad | Hecho cuando… |
|---|---|---|---|---|---|---|
| F01 | Base común ([encargo](tareas/F01-base-comun.md)) | ivan (F01.1–F01.5) · chrysler (F01.6–F01.7) | Hecho (F01.8 opcional no hecho) | — | Imprescindible | Compila; la barra inferior cambia entre 4 fragments; existen todas las Activities; SQLite crea todas las tablas; RetrofitClient y ApiService listos |
| B01 | Backend: proyecto Spring Boot + PostgreSQL en Docker | Marcos | Hecho y probado | — | Imprescindible | Arranca y `GET /api/health` responde |
| B02 | Backend: registro, login, logout y `me` | Marcos | Hecho y probado | B01 | Imprescindible | Endpoints del contrato funcionando con token |
| B03 | Backend: categorías e imágenes | ivan | Hecho y probado | B02 | Imprescindible | Se suben y descargan imágenes; categorías con icono |
| B04 | Backend: gastos (crear, editar, borrar) | ivan | Hecho y probado | B03 | Imprescindible | Permisos y validación de repartos |
| B05 | Backend: grupos y unirse con código | ivan | Hecho y probado | B02 | Imprescindible | Código único de 6 dígitos |
| B06 | Backend: liquidaciones | Marcos | Hecho y probado | B05 | Imprescindible | Crear y borrar con permisos y validaciones |
| B07 | Backend: `GET /api/sync` y `PUT /api/me` | Marcos | Hecho y probado | B04–B06 | Imprescindible | Devuelve solo lo visible y lo cambiado desde `since` |
| B08 | Backend: despliegue en el servidor de Marcos (HTTPS) | Marcos | Hecho (17/12): `https://api-clearaccounts.marcoszhou.dev`, `/api/health` probado desde un móvil con datos móviles; la app apunta ahí por defecto (entorno `prod`) | B07 | Alta | Accesible desde los móviles |
| F02 | Login, registro y sesión persistente | chrysler (pantallas) + Marcos (integración 16/12) | Hecho y probado; cerrar sesión sin probar | F01, B02 | Imprescindible | Con la casilla, al reabrir entra solo; sin ella, pide login |
| F03 | Sincronización manual a SQLite | Marcos | Hecho y probado | F01, B07 | Imprescindible | Tras sincronizar, los datos están en SQLite |
| F04 | Lista de gastos con imágenes y filtros | Marcos | Hecho; filtros y búsqueda sin probar | F03 | Imprescindible | Filas con imagen descargada; los filtros funcionan |
| F05 | Detalle de gasto + compartir texto | Marcos | Hecho y probado | F04 | Imprescindible | Se comparte por WhatsApp |
| F06 | Formulario de gasto personal (crear, editar, borrar) | Marcos | Hecho; editar y borrar sin probar | F03, B04 | Imprescindible | El cambio llega al servidor y a SQLite |
| F07 | Lista de grupos + unirse con código | Marcos | Hecho; unirse desde la interfaz sin probar (por API sí) | F03, B05 | Imprescindible | Otro usuario se une con el código |
| F08 | Formulario de grupo (crear, editar, imagen) | chrysler (imagen y validación) + Marcos (guardar/editar) | Hecho; editar e imagen subida sin probar | F07 | Imprescindible | — |
| F09 | Gasto compartido: pagador, participantes y 3 tipos de reparto | Marcos | Hecho; iguales probado por API; interfaz, exactos y porcentajes sin probar | F06, F08 | Imprescindible | Tests de `SplitCalculator` en verde |
| F10 | Detalle de grupo, deudas simplificadas y compartir resumen | Marcos | Hecho y probado (resumen con defecto de redacción) | F09 | Imprescindible | Tests de `BalanceCalculator` en verde |
| F11 | JobService periódico, «Sincronizar ahora» y notificaciones | Marcos | Hecho; notificación de gasto compartido probada; liquidación y deslizar sin probar | F03 | Imprescindible | Gasto creado en el móvil A → notificación en el B |
| F12 | Navegación offline completa | Marcos | Hecho y probado | F03, F04 | Alta | Prueba del modo avión (6.9) |
| F13 | Liquidaciones | Marcos | Hecho; borrar desde la app hecho y probado en F25 | F10, B06 | Alta | Los saldos se actualizan |
| F14 | Foto del ticket: cámara o galería + subida | Marcos | Hecho sin probar | F06, B03 | Alta | Se ve en el detalle y en la lista |
| F15 | Compartir la foto del ticket | Marcos | Hecho sin probar | F14 | Alta | Se comparte la imagen por WhatsApp |
| F16 | Inicio: resumen del mes + gráfico | Marcos | Hecho; navegación de meses sin probar | F04 | Alta | — |
| F17 | Perfil: datos, foto, preferencias, sincronizar y cerrar sesión | Marcos | Hecho; cambiar nombre/foto y cerrar sesión sin probar | F02, F11 | Media | Cerrar sesión borra los datos locales |
| F18 | Invitación por QR | Marcos | Hecho; escanear sin probar | F07 | Media | Un móvil escanea el QR del otro y se une |
| F19 | Invitación por enlace | Marcos | Parcial: esquema propio sin probar; App Links `https` pendientes (necesitan B08) | F18, B08 | Baja | — |
| ~~F20~~ | ~~Presupuesto + aviso~~ (descartado, ver 6.12) | — | — | — | — | — |
| F22 | Detalle de grupo con pestañas (Gastos · Saldos · Pagos) e información del grupo (miembros, invitar, compartir resumen, editar) | Marcos (DeepSeek) | Hecho y probado (dos móviles contra el servidor) | F10 | Alta | Tres pestañas con `replace`; el icono «i» abre GroupInfoActivity; Editar solo desde ahí |
| F23 | Filtros en los gastos del grupo (búsqueda, mes, categoría, pagador) | Marcos (DeepSeek) | Hecho y probado (dos móviles contra el servidor) | F22 | Media | Cada filtro y su combinación muestran lo esperado |
| F24 | Saldos por persona (saldo entre dos, 6.5) e historial entre dos | Marcos (DeepSeek) | Hecho y probado (dos móviles contra el servidor) | F22 | Alta | Tests de `BalanceCalculator.pairwise` en verde; la suma de los saldos por persona es mi saldo |
| F25 | Historial de pagos del grupo y borrar un pago propio | Marcos (DeepSeek) | Hecho y probado (dos móviles contra el servidor) | F22, F24, B06 | Alta | Se ven todos los pagos con filtro por persona; borrar uno propio recalcula los saldos |
| F26 | Inicio: deudas por persona y grupo, y últimos pagos | Marcos (Opus) | Hecho y probado (dos móviles contra el servidor) | F24, F25 | Media | Cada persona con su grupo e importe; pulsar abre el historial entre dos |
| F28 | Editar grupo con sus propios textos y quitar la foto del grupo ([encargo](tareas/F28-B09-F29-editar-grupo-y-copropietario.md)) | Marcos (Sonnet) | Hecho; falta probar poner y quitar la foto | F08 | Alta | En edición: «Editar grupo» y «Guardar cambios»; la foto se puede quitar |
| B09 | Backend: copropietario del grupo (`co_owner_id`, `PUT /api/groups/{id}/co-owner`) | Marcos (Sonnet) | Hecho (127 tests) | B05 | Alta | Tests en verde; el copropietario puede editar el grupo; desplegado |
| F29 | App: nombrar o quitar copropietario y que pueda editar el grupo (+ arreglo del `since` al migrar SQLite) | Marcos (Sonnet) | Hecho; migración probada; copropietario pendiente de probar | F22, B09 | Alta | El creador lo nombra en la información del grupo; el copropietario edita; no se pierden datos al actualizar |
| F27 | Foto de perfil opcional al crear la cuenta ([encargo](tareas/F27-foto-en-registro.md)) | Marcos (DeepSeek) | Hecho y probado en un móvil real (`dev/marcos`) | F02, F17 | Alta | Registrarse con foto (cámara o galería) la deja en el perfil; sin foto, igual que antes |
| F21 | Pulido, pruebas y demo | Todos | En curso | Todo | Final | Guion de la demo ensayado |

El **estado detallado** (qué está probado y qué no, cómo arrancar todo en local, mapeo rúbrica → clases y guion de la demo) está en [`estado-del-proyecto.md`](estado-del-proyecto.md).

Mientras el backend no esté listo se puede avanzar con datos de prueba en SQLite (ver el encargo de F01) y con las clases de `domain/` (`SplitCalculator`, `BalanceCalculator`), que son Java puro y no dependen de nada.

## 9. Calendario
| Fecha | Objetivo |
|---|---|
| Sáb 5/12 | Setup del repo, documentación y ramas |
| Dom 6 – Lun 7 | F01 en main (chrysler). B01–B03 (Marcos). `SplitCalculator` y `BalanceCalculator` con tests |
| Mar 8 – Vie 11 | F02–F10 y B04–B07; backend desplegado (B08) |
| Sáb 12 – Lun 14 | F11–F18 |
| Mar 15 | **Congelación**: en main solo se arreglan errores. Prueba completa con 2 dispositivos y modo avión |
| Mié 16 | Presentación (cada requisito → clase y método) y ensayo de 7–8 min |
| Jue 17 | Margen. Entregar el ZIP de `app/src/main` + presentación antes de las 23:59 |

## 10. Demo de la defensa (borrador)
1. Login con «Mantener sesión» → cerrar y abrir la app: entra sola.
2. Gasto personal con foto del ticket (cámara) → lista con imagen → detalle → compartir texto y foto.
3. El móvil A crea un gasto en un grupo → el móvil B pulsa «Sincronizar ahora» (o se fuerza el job) → notificación → detalle.
4. Deudas simplificadas del grupo → registrar una liquidación → saldos actualizados.
5. Unirse a un grupo con el código o el QR.
6. Modo avión → reiniciar la app → listas, detalles e imágenes siguen ahí.

Para forzar el JobService sin esperar 15 min: `adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001`.

## 11. Pendientes

- **App contra el servidor (B08):** el backend está desplegado en `https://api-clearaccounts.marcoszhou.dev` y la app apunta ahí por defecto (`clearaccounts.backend=prod`); falta probar el flujo completo de la app contra el servidor.
- **F28, B09 y F29** (editar grupo con sus textos y quitar la foto; copropietario): decididos el 17/12/2026; B09 cambia el backend (columna nueva con `null`) y hay que desplegarlo antes de publicar la app con F29. Encargo en [`tareas/F28-B09-F29-editar-grupo-y-copropietario.md`](tareas/F28-B09-F29-editar-grupo-y-copropietario.md).
- **App Links `https`** del enlace de invitación (F19); mientras tanto, solo `clearaccounts://join/…`.
- **F22–F26** (pantalla de grupo con pestañas, saldos por persona, historial de pagos e Inicio): hechas en `dev/marcos` el 17/12/2026 (sin cambios en el backend), falta probarlas en el dispositivo y fusionarlas en `main`; encargo en [`tareas/F22-F26-grupo-saldos-pagos.md`](tareas/F22-F26-grupo-saldos-pagos.md).
- Probar en dispositivo lo marcado como «hecho sin probar» en [`estado-del-proyecto.md` §5](estado-del-proyecto.md#5-hecho-pero-no-probado-probar-antes-de-la-demo).
- **¿El ZIP debe incluir `build.gradle.kts` y `libs.versions.toml`?** Las dependencias están fuera de `app/src/main`: preguntar al profesor en el foro.
- Que chrysler e ivan traigan `main` a sus ramas (`dev/marcos` ya está fusionada), preparar el ZIP + la presentación y ensayar la defensa (18/12/2026, 12:15, Hemiciclo 1003, ≤ 10 min).

## 12. Origen
Versión mejorada del PDF «Clear Balance — Plan de desarrollo» (la app se llama ahora ClearAccounts), contrastada con la página de requisitos y las sesiones del curso en Moodle el 5/12/2026.

## 13. Historial de cambios
| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión a partir del PDF y de las decisiones del equipo | Marcos (con IA) |
| 2026-12-05 | Se descartan los presupuestos: fuera F20, el canal y la preferencia de notificación de presupuesto | Marcos (con IA) |
| 2026-12-05 | F02: el registro pasa por un código de 6 dígitos enviado por correo; la cuenta se crea al confirmarlo | Marcos (con IA) |
| 2026-12-06 | F02 (B02.5): la pantalla del código envía también la contraseña (en memoria, sin guardarla); «Reenviar código» con espera de 60 s y máximo 3 reenvíos | Marcos (con IA) |
| 2026-12-15 | Mapa de funcionalidades (§8): B03, B04 y B05 asignados a ivan | ivan (con IA) |
| 2026-12-17 | §8 mapa al día (responsables, estado por funcionalidad y enlace a `estado-del-proyecto.md`); cabecera con defensa (18/12 12:15, Hemiciclo 1003) y nota (80/20, mínimo 5); §6.8 enlace limitado a `clearaccounts://join/…`; §11 pendientes reales | Marcos (con IA) |
| 2026-12-17 | B08 hecho (backend desplegado); la app sigue en local | Marcos (con IA) |
| 2026-12-17 | B08 y §11: la app apunta al servidor por defecto; `dev/marcos` ya está en `main` | Marcos (con IA) |
| 2026-12-17 | F22–F26 decididas: §4.4 Inicio con deudas por persona y últimos pagos; §4.10 detalle de grupo con pestañas Gastos · Saldos · Pagos, §4.10.1 GroupInfoActivity y §4.10.2 PairHistoryActivity; §5 navegación; §6.5 «Saldo entre dos personas»; §6.6 borrar e historial de pagos; §8 y §11 | Marcos (con IA) |
| 2026-12-17 | §4.2 y §8: F27, la foto de perfil opcional del registro se sube tras confirmar el código (ya estaba pedida pero no programada) | Marcos (con IA) |
| 2026-12-17 | §4.10 y §8: F22–F26 hechas en `dev/marcos` (sin probar en el dispositivo; F26 la programó Opus), F27 probada en un móvil real, F13 borrar pago hecho en F25; §11 al día | Marcos (con IA) |
| 2026-12-17 | §4.9, §4.10.1, §6.7, §8 y §11: F28 (textos de editar grupo y quitar la foto), B09 y F29 (copropietario: puede editar el grupo; solo el creador lo nombra o lo quita) | Marcos (con IA) |
| 2026-12-17 | §8: estado de F22–F29 y B09 tras las pruebas con dos móviles contra el servidor | Marcos (con IA) |
