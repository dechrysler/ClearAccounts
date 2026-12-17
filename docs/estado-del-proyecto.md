# Estado del proyecto — ClearAccounts (a 17/12/2026)

> **Léeme primero si acabas de llegar.** Explica en qué punto está el proyecto, cómo
> arrancarlo en local, qué está probado y qué no, y qué falta para entregar y defender.
> Fecha de los datos: **17/12/2026**, rama `main` (PR #1–#8 fusionados), entrega el mismo
> día a las 23:59.
> Documentos relacionados: [especificación funcional](especificacion-funcional.md) ·
> [arquitectura](arquitectura.md) · [modelo de datos y API](modelo-datos-y-api.md) ·
> [guía del backend](backend-guia.md) · [aviso para chrysler](tareas/cambios-de-marcos-para-chrysler.md).

## 1. Resumen

- **Qué es:** app Android (Java + XML) para registrar gastos personales y dividir gastos en
  grupos, con backend propio **Spring Boot + PostgreSQL** en `backend/`.
- **Qué hay hecho:** backend **B01–B08**, con **115 tests en verde**, y desplegado en
  **https://api-clearaccounts.marcoszhou.dev** (§3.5); app Android con todas las pantallas y funcionalidades **F01–F19** implementadas.
  Los tests unitarios de la app (dinero, repartos, saldos, JSON) están en verde.
- **Qué está probado en emulador (Pixel 10 Pro XL, Android 17)** contra el backend local:
  registro con código por correo, «Mantener sesión», gasto personal con foto de lista,
  detalle, compartir texto, grupo, invitación (código y QR mostrado), gasto compartido
  (creado por API), notificación al forzar el JobService, saldos y deudas simplificadas,
  registrar un pago, modo avión + reinicio y modo oscuro.
- **Qué está hecho pero no probado** (probar antes de la demo): foto del ticket con cámara o
  galería, compartir foto, editar y borrar gasto, repartos exactos y porcentajes desde la
  interfaz, escanear QR, unirse por código desde la interfaz, enlace de invitación, editar
  grupo e imagen de grupo, cambiar nombre/foto de perfil, notificación de liquidación,
  filtros y búsqueda de gastos, navegación de meses en Inicio, deslizar para sincronizar,
  cerrar sesión, girar la pantalla en formularios y móvil real por USB. Lista completa en §5.
- **Qué falta:** terminar de probar la app contra el servidor (ya apunta a él por defecto;
  sincronizar y unirse a un grupo funcionan desde un móvil real), enlace `https` de
  invitación (F19), borrar liquidación desde la app, salir de un grupo, y la entrega en
  Moodle (ZIP + presentación).
- **Backend (17/12):** corre en local con Docker en el PC de cada uno **y** está desplegado
  en el servidor de Marcos (B08, §3.5). **La app apunta por defecto al servidor**; para
  usar el backend local se pone `clearaccounts.backend=local` en `local.properties` (§3.2).

## 2. Moodle: requisitos, entrega y defensa

### 2.1 Requisitos (curso *Programming for Mobile Devices*, UPM 2026-27)

- **Mínimos (hasta 5 puntos):** tarea en segundo plano que habla con una API; custom list
  view con información descargada del servidor (con multimedia); actividad o fragmento
  secundario con información extendida; notificaciones; compartir datos de texto.
- **Opcionales (hasta 5 puntos en total; máximo 5 cuentan):** login con check para mantener
  la sesión (1), navegación offline con SQLite local (2), JobService (2), compartir
  multimedia (1), sensor adicional (2), edición e inserción de datos (1), fragments (1).
- **«Navegación offline (usando un repositorio local SQLite)»:** la página no exige que todo
  funcione sin internet; basta con consultar lo guardado. **Interpretación del equipo:** la
  lectura se hace siempre desde SQLite y las escrituras (crear, editar, borrar) requieren
  conexión. Está documentado en [especificación §6.9](especificacion-funcional.md#69-sincronización-y-modo-sin-conexión-f03-f11-f12).
- **Uso de IA:** no hay normas específicas en Moodle más allá de la normativa general de
  plagio de la UPM. El equipo debe poder explicar todo el código.

### 2.2 Entrega

- **Jueves 17/12/2026 a las 23:59**, en la tarea de Moodle: un ZIP por grupo con el código y
  la configuración (contenido de la carpeta `main`, es decir `app/src/main`) **y** la
  presentación (ppt o similar). Checklist en §10.
- ⚠️ **Por confirmar:** si el ZIP debe incluir también `app/build.gradle.kts` y
  `gradle/libs.versions.toml` (las dependencias están ahí); preguntar en el foro.

### 2.3 Defensa (nota: 80 % prototipo, 20 % defensa; mínimo 5 en cada parte)

- **Grupo 08: viernes 18/12/2026 a las 12:15**, **Hemiciclo 1003** (sesión 2). Estar todos a
  las **12:00**. El portátil de algún miembro se conecta al proyector por **HDMI**.
- **Máximo 10 minutos incluyendo la demo.** **Hablan todos** los miembros. Centrarse en la
  teoría y ejemplos de clase; después hay turno de preguntas de los profesores.
- Guion propuesto en §9.

## 3. Cómo arrancar todo en local

### 3.1 Backend (Spring Boot + PostgreSQL + Mailpit en Docker)

Requisitos: **Git** y **Docker Desktop abierto** (esperar a que la ballena esté quieta). No
hace falta Java ni Maven para el camino de Docker.

```powershell
cd backend
Copy-Item .env.example .env    # solo la primera vez
```

Rellena en `backend/.env`:
- `DB_PASSWORD`: la contraseña que quieras para tu PostgreSQL local.
- `JWT_SECRET`: una clave aleatoria de al menos 32 bytes. Genérala y pega el resultado:

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
```

Arranca **todo** (PostgreSQL, Mailpit y backend):

```powershell
docker compose up -d --build
```

Comprueba:
- <http://localhost:8080/api/health> → `{"status":"ok"}`
- <http://localhost:8080/swagger-ui.html> → Swagger con todos los controladores
- <http://localhost:8025> → Mailpit: aquí llega el correo con el código de registro

Si el puerto **5432** del PC está ocupado, añade `DB_HOST_PORT=5433` en `backend/.env` y
vuelve a ejecutar `docker compose up -d`. Comandos del día a día:

| Para | Comando (desde `backend/`) |
|---|---|
| Ver el log | `docker compose logs -f backend` |
| Actualizar tras un `git pull` | `docker compose up -d --build backend` |
| Parar manteniendo datos | `docker compose down` |
| Parar y borrar la base de datos | `docker compose down -v` |
| Desarrollar con Java (sin contenedor del backend) | `docker compose up -d postgres mailpit` y `.\mvnw.cmd spring-boot:run` |

> **Aviso:** en el `docker-compose.yml` local las imágenes subidas (`/app/uploads` del
> contenedor) no están en un volumen, así que se pierden al recrear el contenedor
> (`docker compose up -d --build backend`). Es aceptable en local; en el servidor
> (`docker-compose.prod.yml`, §3.5) sí hay volumen `uploads`. Las categorías se vuelven a sembrar al arrancar.

### 3.2 App Android en el emulador

1. En `local.properties` (en la raíz del repo, no se sube a git; `sdk.dir` lo pone Android
   Studio):
   ```properties
   clearaccounts.backend=local
   ```
   `prod` (el servidor, `https://api-clearaccounts.marcoszhou.dev/`) es el valor por defecto
   si no se pone nada. `local` usa `http://10.0.2.2:8080/` en el emulador; para una IP
   concreta de la wifi: `clearaccounts.apiBaseUrl=http://192.168.1.50:8080/` (tiene
   prioridad).
2. Compila e instala:
   ```powershell
   .\gradlew.bat assembleDebug
   ```
   o pulsa *Run* en Android Studio con el emulador encendido (Pixel 10 Pro XL, Android 17).
   - Si Gradle falla al elegir el JRE de VS Code (sin `jlink`), solución puntual en ese PC:
     ```powershell
     .\gradlew.bat assembleDebug "-Porg.gradle.java.installations.auto-detect=false" "-Porg.gradle.java.installations.paths=$env:JAVA_HOME"
     ```
     La CI de GitHub no tiene este problema.
3. Con `local`, la app habla con `10.0.2.2:8080` (el PC visto desde el emulador).
   `network_security_config.xml` solo permite HTTP sin cifrar para `10.0.2.2` y `localhost`.
   Sin esa línea (o con `prod`) habla con el servidor por HTTPS y no hace falta el backend
   local.
4. En **Android 17**, al primer login/registro la app pide `ACCESS_LOCAL_NETWORK` (el diálogo
   lo llama «dispositivos cercanos»): **aceptarlo**.

### 3.3 App Android en un móvil real por USB

1. En `local.properties`: `clearaccounts.backend=local` y `clearaccounts.apiBaseUrl=http://localhost:8080/`.
2. Recompila e instala en el móvil (Android Studio o `adb install -r`).
3. Redirige el puerto del móvil al PC:
   ```powershell
   adb reverse tcp:8080 tcp:8080
   ```
   (hay que repetirlo si se desconecta el cable o se reinicia `adb`).
4. Acepta también el permiso de red local en Android 17.

### 3.4 Forzar el JobService (demo)

```powershell
adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001
```

`1001` es el job periódico (`JobUtils.JOB_ID_PERIODIC`, cada 15 min); `1002` es el de
«Sincronizar ahora». En la app, «Sincronizar ahora» está en Perfil y deslizar hacia abajo en
Inicio, Gastos y Grupos.

### 3.5 Backend desplegado en el servidor (B08)

Desde el 17/12/2026 el backend también corre en el servidor casero de Marcos y es accesible
desde Internet en **https://api-clearaccounts.marcoszhou.dev** (comprobar con
`/api/health`, que devuelve `{"status":"ok"}`). Detalle y comandos en
[`backend-guia.md` §9](backend-guia.md#9-despliegue-en-el-servidor-b08).

- **Camino de una petición:** Cloudflare (CNAME con proxy) → Cloudflare Tunnel `homelab` →
  Nginx en Docker (certificado wildcard `*.marcoszhou.dev` que ya existía) → contenedor
  `clearaccounts-backend:8080` por la red Docker `proxy`. No se ha abierto ningún puerto.
- **Docker:** `backend/docker-compose.prod.yml` (proyecto `clearaccounts`): PostgreSQL y
  backend **sin puertos publicados**, volúmenes `pgdata` (datos) y `uploads` (imágenes),
  Swagger apagado (`SWAGGER_ENABLED=false`) y sin Mailpit.
- **Correo:** SMTP de Gmail con autenticación (`MAIL_USERNAME`, `MAIL_PASSWORD` = contraseña
  de aplicación, SSL en el puerto 465). En local no cambia nada: sigue Mailpit.
- **En el servidor:** código en `/home/marcos/apps/web/clearaccounts` (rama `main`), secretos solo en `backend/.env` del servidor (permisos
  600, excluido de git), Nginx en `~/infra/web/nginx/conf.d/clearaccounts.conf`, rewrite
  de AdGuard para que en la LAN resuelva directo al servidor.
- **Desarrollo frente a producción:** cada uno sigue desarrollando y probando el backend en
  local (§3.1); el servidor solo lo actualiza Marcos. Reglas para no romperlo (columnas
  nuevas con `null` o valor por defecto, variables de entorno en los dos compose) en
  [`backend-guia.md` §9.1](backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor).
- **Actualizar:** `git pull` y, en `backend/`,
  `docker compose -f docker-compose.prod.yml up -d --build`.
- **Probado (17/12):** `/api/health` → 200 desde este PC y desde un móvil real **con datos
  móviles** (fuera de la red de casa); imágenes de categorías servidas; Swagger → 404;
  `POST /api/auth/register` → 202 sin errores de SMTP en el log.
- **Probado con la app (17/12):** la release instalada en un móvil real sincroniza
  (`GET /api/sync` → 200) y se une a un grupo (`POST /api/groups/join` → 200); se ve en los
  logs de Nginx del servidor.
- **Probado (17/12, tarde):** registro desde la app en un móvil real con el **código recibido
  por Gmail**, y **subida de la foto de perfil a través de Nginx** (`POST /api/images` 201,
  `PUT /api/me` 200); también crear un gasto y registrar un pago contra el servidor.
- **La app apunta aquí por defecto** (`clearaccounts.backend=prod`). Al ser HTTPS no hace
  falta tocar `network_security_config.xml`. Hay una **release** con el APK (la última es la **v1.2**) en
  <https://github.com/dechrysler/ClearAccounts/releases>.
- **Pendiente de seguridad (Marcos):** rotar la contraseña de aplicación de Gmail y
  actualizarla en el `backend/.env` del servidor y en la configuración de `mailform`.

### 3.6 APK para instalar sin compilar (release de GitHub)

En <https://github.com/dechrysler/ClearAccounts/releases> está la **v1.2** (17/12, con el nuevo icono de F01.7;
antes la v1.1 con F22–F29 y B09, y la v1.0) con el APK adjunto dos veces: `ClearAccounts-1.2.apk` y `ClearAccounts.apk`. Este
segundo nombre no cambia entre versiones, así que la descarga directa siempre da la última:
<https://github.com/dechrysler/ClearAccounts/releases/latest/download/ClearAccounts.apk>. Es la build **debug** con la URL de producción, la misma que se instala con
`adb install`; sirve para enseñársela a alguien sin Android Studio. En el móvil hay que
permitir instalar apps de fuentes desconocidas (en Xiaomi, además, dar permiso a «Shell»
o instalar desde el explorador de archivos).

**Publicar una versión nueva:** compilar con el entorno que se quiera publicar (normalmente
`prod`), y en GitHub → *Releases* → *Draft a new release*, subir `versionCode` y `versionName` en `app/build.gradle.kts` (PR), elegir la etiqueta (`v1.2`,
`v1.3`…), subir el APK y describir los cambios. Los archivos van adjuntos a la release, no
en el repo.


## 4. Funcionalidades y estado

IDs según [especificación §8](especificacion-funcional.md#8-mapa-de-funcionalidades).
Estados: **Hecho y probado** (en el emulador contra el backend local o con tests) ·
**Hecho sin probar** (código y tests, falta prueba en dispositivo) · **Pendiente**.

| ID | Funcionalidad | Responsable | Estado |
|---|---|---|---|
| B01 | Backend: proyecto Spring Boot + PostgreSQL en Docker + `/api/health` | Marcos | Hecho y probado |
| B02 | Backend: registro con código por correo, login JWT, `GET /api/me`, logout | Marcos | Hecho y probado |
| B03 | Backend: categorías e imágenes | ivan | Hecho y probado |
| B04 | Backend: gastos (crear, editar, borrar) | ivan | Hecho y probado |
| B05 | Backend: grupos y unirse con código | ivan | Hecho y probado |
| B06 | Backend: liquidaciones | Marcos | Hecho y probado (backend; borrar desde la app pendiente, §6) |
| B07 | Backend: `GET /api/sync?since=` y `PUT /api/me` | Marcos | Hecho y probado |
| B08 | Backend: despliegue en servidor con HTTPS | Marcos | Hecho (17/12): `https://api-clearaccounts.marcoszhou.dev`, probado `/api/health` desde un móvil con datos móviles; la app apunta ahí por defecto (§3.5) |
| F01 | Base común (proyecto, modelos, SQLite, Retrofit, imágenes, navegación, tema) | ivan (F01.1–F01.5) y chrysler (F01.6–F01.7) | Hecho y probado (F01.8 opcional no hecho) |
| F02 | Login, registro con código y sesión persistente | chrysler (pantallas) + Marcos (integración 16/12) | Hecho y probado (registro, código, «Mantener sesión»); cerrar sesión sin probar |
| F03 | Sincronización manual a SQLite | Marcos | Hecho y probado (al abrir, deslizar y «Sincronizar ahora») |
| F04 | Lista de gastos con imágenes y filtros | Marcos | Hecho y probado la lista con imágenes; **filtros y búsqueda sin probar** |
| F05 | Detalle de gasto + compartir texto | Marcos | Hecho y probado |
| F06 | Formulario de gasto personal (crear, editar, borrar) | Marcos | Crear probado; **editar y borrar sin probar** |
| F07 | Lista de grupos + unirse con código | Marcos | Lista y crear probado; **unirse por código desde la interfaz sin probar** (por API sí) |
| F08 | Formulario de grupo (crear, editar, imagen) | chrysler (imagen y validación) + Marcos (guardar/editar) | Crear grupo probado; **editar e imagen subida sin probar** |
| F09 | Gasto compartido: pagador, participantes y 3 repartos | Marcos | Reparto en partes iguales y saldos probados con un gasto creado por API; **alta compartida desde la interfaz y repartos exactos/porcentajes sin probar** |
| F10 | Detalle de grupo, deudas simplificadas y compartir resumen | Marcos | Hecho y probado (detalle, saldos, deudas, liquidación desde la deuda); compartir resumen con defecto menor de texto (§7) |
| F11 | JobService periódico, «Sincronizar ahora» y notificaciones | Marcos | Notificación de gasto compartido al forzar el job: probada. **Notificación de liquidación y deslizar para sincronizar sin probar** |
| F12 | Navegación offline completa | Marcos | Hecho y probado (modo avión + reiniciar: listas, Inicio, detalles e imágenes) |
| F13 | Liquidaciones | Marcos | Registrar pago desde la deuda: probado («Estás al día»). Borrar liquidación desde la app: hecho y probado en **F25** (pulsación larga; desaparece también en el otro móvil) |
| F14 | Foto del ticket: cámara o galería + subida | Marcos | **Hecho sin probar** |
| F15 | Compartir la foto del ticket | Marcos | **Hecho sin probar** |
| F16 | Inicio: resumen del mes + gráfico | Marcos | Hecho y probado (total, gráfico, últimos); **navegación de meses sin probar** |
| F17 | Perfil: datos, foto, preferencias, sincronizar y cerrar sesión | Marcos | Modo oscuro y sincronización probados; **cambiar nombre/foto y cerrar sesión sin probar** |
| F18 | Invitación por QR | Marcos | Mostrar el QR en el diálogo de invitar: probado. **Escanear QR con la cámara sin probar** |
| F19 | Invitación por enlace | Marcos | Parcial: esquema propio `clearaccounts://join/123456` implementado **sin probar**; App Links `https` pendientes (necesitan despliegue) |
| F21 | Pulido, pruebas y demo | Todos | En curso: falta ensayar la defensa y cerrar la entrega |
| F22 | Detalle de grupo con pestañas (Gastos · Saldos · Pagos) e información del grupo con fotos de los miembros | Marcos (DeepSeek) | **Hecho y probado** (17/12, dos móviles reales contra el servidor) |
| F23 | Filtros en los gastos del grupo | Marcos (DeepSeek) | **Hecho y probado** (17/12, dos móviles reales contra el servidor) |
| F24 | Saldos por persona (saldo entre dos) e historial entre dos | Marcos (DeepSeek) | **Hecho y probado** (17/12, dos móviles reales contra el servidor) |
| F25 | Historial de pagos del grupo y borrar un pago propio (cierra F13) | Marcos (DeepSeek) | **Hecho y probado** (17/12, dos móviles reales contra el servidor) |
| F26 | Inicio: deudas por persona y grupo, y últimos pagos | Marcos (DeepSeek) | **Hecho y probado** (17/12, dos móviles reales contra el servidor) |
| F27 | Foto de perfil opcional al crear la cuenta (se sube tras confirmar el código) | Marcos (DeepSeek) | **Hecho y probado** en `dev/marcos` (17/12, móvil real contra el servidor: registro con foto → `verify` 201, `POST /api/images` 201, `PUT /api/me` 200) |

| F28 | Editar grupo con sus propios textos y quitar la foto del grupo | Marcos (Sonnet) | **Hecho**; probados los textos de edición; falta poner y quitar la foto del grupo en un móvil |
| B09 | Backend: copropietario del grupo (`co_owner_id` nullable, `PUT /api/groups/{id}/co-owner`) | Marcos (Sonnet) | **Hecho** (127 tests en verde); se despliega con el PR de F22–F29 |
| F29 | App: nombrar o quitar copropietario, que pueda editar el grupo, y arreglo del `since` al migrar SQLite | Marcos (Sonnet) | **Hecho**; probada la migración de SQLite a la versión 2 en dos móviles (sin pérdida de datos); falta probar el copropietario con B09 desplegado |

**F28, B09 y F29** (17/12/2026): pedidos por Marcos tras probar F22. Orden F28 → B09 → F29;
encargo en [`tareas/F28-B09-F29-editar-grupo-y-copropietario.md`](tareas/F28-B09-F29-editar-grupo-y-copropietario.md).
B09 es el primer cambio del backend desde el despliegue: columna nueva con `null` (regla de
[`backend-guia.md` §9.1](backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor)).

**F22–F27** (17/12/2026): mejoras de la pantalla de grupo, Inicio y registro pedidas por Marcos,
**ya programadas en `dev/marcos`** (F22–F25 y F23 con DeepSeek revisado por Opus; F26 por Opus;
F27 probada en un móvil real). Falta probar F22–F26 en el dispositivo (§5, puntos 18–23). Solo
app (sin cambios en el backend ni en el esquema de SQLite). Se programan en `dev/marcos` en
el orden F22 → F27 → F24 → F25 → F23 → F26 (F27: [encargo](tareas/F27-foto-en-registro.md)) y **solo se fusionan en `main` cuando estén probadas**:
si no da tiempo antes de la entrega, el ZIP sale del `main` actual. Encargo:
[`tareas/F22-F26-grupo-saldos-pagos.md`](tareas/F22-F26-grupo-saldos-pagos.md).

Backend: **115 tests en verde** (`.\mvnw.cmd test`). App: tests JUnit en verde (`MoneyTest`,
`SplitCalculatorTest`, `BalanceCalculatorTest`, `ModelJsonTest`, `ApiDtoJsonTest`,
`ApiUrlsTest`).

## 5. Hecho pero no probado (probar antes de la demo)

1. Foto del ticket con cámara o galería y subida al servidor (`ExpenseFormActivity`,
   `PhotoPicker`, `ImageRepository`).
2. Compartir la foto del ticket (`ExpenseDetailActivity` → `ShareUtils.shareImage`).
3. Editar y borrar un gasto (`ExpenseFormActivity` en modo edición, `ExpenseDetailActivity`).
4. Repartos **importes exactos** y **porcentajes** desde la interfaz (la lógica de
   `SplitCalculator` sí tiene tests).
5. Escanear el QR de invitación (necesita cámara real o del emulador; ZXing).
6. Unirse a un grupo con el código desde la interfaz (solo se probó por API).
7. Enlace `clearaccounts://join/123456` (`JoinLinkActivity`).
8. Editar un grupo y subir su imagen (`GroupFormActivity`).
9. Cambiar nombre y foto de perfil (`ProfileFragment` → `UserRepository.updateMe`).
10. ~~Notificación de liquidación recibida~~: **probada** el 17/12 (dos móviles, servidor de producción).
11. Filtros y búsqueda en Gastos (`ExpensesFragment`, `ExpenseFilter`).
12. Navegación de meses en Inicio (`HomeFragment`).
13. Deslizar para sincronizar (`SwipeRefreshLayout`).
14. Cerrar sesión (borra SQLite, imágenes, jobs y notificaciones; `SessionActions`).
15. Girar la pantalla en los formularios (`PhotoPicker.saveState/restoreState`, estado de
    `ExpenseFormActivity`).
16. Móvil real por USB con `adb reverse tcp:8080 tcp:8080`.
17. Crear un gasto compartido desde la interfaz marcando «Compartido» (se probó el flujo con
    el gasto creado por API).
18. **F22:** pestañas Gastos · Saldos · Pagos del grupo, girar la pantalla, y la información del
    grupo (icono «i») con la foto de cada miembro, Invitar, Compartir resumen y Editar.
19. **F23:** filtros de los gastos del grupo (búsqueda, mes, categoría, pagado por) y sus mensajes
    de lista vacía.
20. **F24:** pestaña Saldos (cada persona con su foto e importe, filtro) y que la suma cuadre con
    «mi saldo»; historial entre dos y «Registrar pago» relleno que deja el saldo a 0.
21. **F25:** pestaña Pagos con filtro por persona; borrar un pago propio con pulsación larga (y el
    aviso con uno ajeno o sin conexión).
22. **F26:** Inicio con «Con quién» y «Últimos pagos»; pulsar abre el historial o la pestaña Pagos.
23. Con dos móviles: borrar un pago en uno y comprobar que desaparece en el otro al sincronizar.

## 6. No hecho / pendientes conocidos

- **App contra el servidor:** probado desde un móvil real: registro con código por Gmail,
  subida de fotos, sincronizar, unirse a un grupo, crear un gasto y registrar un pago.
- **Borrar liquidación desde la app:** hecho en **F25** (pulsación larga en la pestaña Pagos o en el
  historial entre dos); falta probarlo en el dispositivo.
- **F22–F26** (pestañas del grupo, saldos por persona, historial de pagos e Inicio): hechas en
  `dev/marcos`, falta probarlas en el dispositivo y fusionarlas en `main` (§4, §5).
- **Salir de un grupo / borrar un grupo:** fuera de alcance.
- **App Links `https`** para el enlace de invitación (F19): necesitan el dominio desplegado.
  Mientras tanto, el enlace es `clearaccounts://join/123456` (WhatsApp no lo hace pulsable).
- **F01.8** (datos de prueba en debug): opcional, no hecho.
- **Entrega:** que chrysler e ivan traigan `main` a sus ramas (`dev/marcos` ya está
  fusionada: PR #6–#8), ZIP de `app/src/main` + presentación, ensayo de la defensa.
- **Por confirmar:** si el ZIP debe incluir `app/build.gradle.kts` y `gradle/libs.versions.toml`.

## 7. Defectos conocidos

- El texto compartido del resumen de grupo dice «Tú paga X a Y» (gramática; revisar
  `strings.xml` / `ShareUtils`).
- La etiqueta del filtro de mes se corta («Todos lo…») en Gastos.
- **Pantalla de grupo en horizontal (F22):** la cabecera fija, los botones y las pestañas ocupan toda la
  altura y no se ve la lista de la pestaña. Encontrado en las pruebas del 17/12.
- **La pantalla abierta no se refresca tras la sincronización del JobService** (los datos sí llegan a
  SQLite; se ven al volver a la pantalla o al deslizar). Ya pasaba antes de F22.
- «Pagado por **Tú**» en la lista de gastos del grupo (debería ser «Pagado por ti»).
- El subtítulo del historial entre dos se corta («Pagó Mark · tu…»).
- Las pantallas están en el paquete raíz `es.upm.clearaccounts` y no en `ui/` (decisión
  tomada: se quedan así; [arquitectura §4](arquitectura.md#4-paquetes-y-clases) refleja el
  árbol real).
- En el PC de Marcos, Gradle elige el JRE de VS Code (sin `jlink`) y falla; solución puntual
  en §3.2. La CI no tiene el problema.
- `docs/tareas/F01-base-comun.md` describía a chrysler como autor de F01.1–F01.5, pero las
  hizo ivan; se ha añadido una nota al principio.
- mobile-mcp a veces no acierta al pulsar por `ref` en filas de `ListView`: usar coordenadas.

## 8. Mapeo rúbrica → clases (para la defensa)

Rutas relativas a `app/src/main/java/es/upm/clearaccounts/` salvo que se indique.

| Requisito (Moodle) | Dónde está en el código |
|---|---|
| Tarea en segundo plano que habla con una API | `data/repository/SyncRepository` + `AppExecutors` (ExecutorService) + `data/remote/RetrofitClient`, `ApiService` (Retrofit) |
| Custom list view con información del servidor (multimedia) | `ExpensesFragment` + `adapter/ExpenseAdapter` (imagen del ticket o icono de la categoría, descargada con `data/image/ImageLoader`); `GroupsFragment` + `adapter/GroupAdapter` (imagen o icono del grupo) |
| Actividad o fragmento secundario con información extendida | `ExpenseDetailActivity` y `GroupDetailActivity` |
| Notificaciones | `notifications/NotificationHandler` (canales `shared_expenses` y `settlements`) + `notifications/ChangeNotifier` |
| Compartir datos de texto | `util/ShareUtils.shareText` (detalle de gasto, resumen de grupo y código de invitación) |
| Login con check para mantener la sesión | `LoginActivity` (casilla `cbRememberSession`) + `session/SessionManager` y `session/TokenCipher` (Android Keystore) |
| Navegación offline con SQLite | `data/local/ClearAccountsDbHelper` y DAOs + `SyncRepository` + `ImageLoader` (disco) + aviso sin conexión en `MainActivity` |
| JobService | `sync/SyncJobService` + `sync/JobUtils` |
| Compartir multimedia | `ExpenseDetailActivity` («Compartir foto del ticket» → `ShareUtils.shareImage`) + `FileProvider` (`res/xml/file_paths.xml`) |
| Sensor adicional | Cámara: `util/PhotoPicker` (`TakePicture`) y escáner QR de ZXing |
| Edición e inserción de datos | `ExpenseFormActivity`, `GroupFormActivity`, liquidaciones (en `GroupDetailActivity`), perfil (`ProfileFragment`) |
| Uso de fragments | `MainActivity` con 4 fragments: `HomeFragment`, `ExpensesFragment`, `GroupsFragment`, `ProfileFragment` (con F22, también las 3 pestañas de `GroupDetailActivity`: `GroupExpensesFragment`, `GroupBalancesFragment`, `GroupPaymentsFragment`) |

## 9. Guion de la demo (≤ 10 minutos, hablan todos)

Preparación: la app instalada (por defecto usa el servidor, así que basta con datos o wifi;
el código de registro llega por correo real). Alternativa sin Internet: backend local
arrancado, `clearaccounts.backend=local` y `adb reverse` si es móvil (el código llega a
Mailpit). Dos usuarios de prueba (uno en cada móvil o emulador; con el backend local el
segundo puede crearse desde Swagger).

| Tiempo | Quién | Qué |
|---|---|---|
| 0:00–1:30 | Miembro A | Qué es ClearAccounts, requisitos de la rúbrica que cubre y arquitectura en 1 minuto (Activities/Fragments → repositorios → Retrofit → backend Spring Boot/PostgreSQL; SQLite como caché local). |
| 1:30–3:30 | Miembro B | Demo en vivo: registro con código (correo, o Mailpit en local) → «Mantener sesión» → cerrar y reabrir la app (entra solo) → crear gasto personal con categoría → lista con imagen → detalle → **Compartir texto** → foto del ticket y «Compartir foto». |
| 3:30–6:30 | Miembro C | Grupo: crear grupo → Invitar (código y QR) → segundo usuario se une con el código (o por API si el tiempo aprieta) → añade un gasto compartido → en el otro móvil **forzar el JobService**: `adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001` → llega la **notificación** → abrir el detalle. Ver deudas simplificadas y registrar un pago («Estás al día»). |
| 6:30–8:00 | Miembro A | **Modo avión** → cerrar del todo la app → reabrir → Inicio (total, gráfico), Gastos, Grupos, detalle e imágenes siguen ahí; aviso «Sin conexión». Explicar SQLite como caché y que las escrituras piden conexión. |
| 8:00–9:30 | Miembro B / C | Cierre: mapeo rápido de cada requisito a su clase (§8) y defensa de decisiones (JobService frente a WorkManager, ListView frente a RecyclerView, céntimos en `long`, JWT HS256, Keystore). |

Consejos: ensayar una vez con cronómetro; si algo falla en directo, no depurar, pasar al
siguiente paso ya probado y explicarlo con el código abierto.

## 10. Checklist de entrega (17/12/2026 antes de las 23:59)

- [x] Lo de `dev/marcos` está en `main` (PR #6, #7 y #8, 17/12). Falta que chrysler e ivan
      traigan `main` a sus ramas antes de fusionar nada suyo.
- [ ] `.\gradlew.bat assembleDebug testDebugUnitTest` en verde en `main`.
- [ ] `cd backend; .\mvnw.cmd test` en verde.
- [ ] Probar en el emulador la lista de §5 que dé tiempo (prioridad: foto del ticket, editar y
      borrar gasto, unirse con código desde la interfaz, filtros, cerrar sesión).
- [ ] Generar el ZIP del código desde la raíz del repo (con `main` actualizado):
      ```powershell
      Compress-Archive -Path app\src\main\* -DestinationPath ClearAccounts-Grupo08.zip
      ```
      Comprobar que dentro están `AndroidManifest.xml`, `java/` y `res/`.
- [ ] Presentación (PowerPoint o similar) con: problema, requisitos/opcionales, arquitectura,
      pantallas, mapeo rúbrica → clases, y guion de demo. Incluir una captura del diagrama de
      arquitectura de [arquitectura §1](arquitectura.md#1-visión-general).
- [ ] Subir a Moodle el ZIP y la presentación.
- [ ] Ensayar la defensa con cronómetro (≤ 10 min) y preparar respuestas a preguntas típicas
      (hilos, `ExecutorService`, ciclo de vida, SQLite, JWT, Keystore, permisos, JobService).

## 11. Próximos pasos

1. **Inmediato (antes de la entrega):** probar §5 (ya se puede hacer contra el servidor) y
   corregir lo que falle, siempre con PR a `main`.
2. **Después de la entrega (si se retoma):** App Links `https` (F19, el dominio ya existe),
   borrar liquidación desde la app y corregir los defectos menores de §7.

## 12. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Primera versión: estado del proyecto a 17/12/2026 (estado por funcionalidad, arranque en local, hecho/no probado, rúbrica → clases, guion de demo y checklist de entrega) | Marcos (con IA) |
| 2026-12-17 | B08 hecho: nueva §3.5 (backend en `https://api-clearaccounts.marcoszhou.dev`, qué está probado y qué no); resumen, tabla de estado, pendientes y próximos pasos actualizados; la app sigue en local | Marcos (con IA) |
| 2026-12-17 | §3.5: enlace a las reglas de desarrollo frente a producción (`backend-guia.md` §9.1) | Marcos (con IA) |
| 2026-12-17 | §3.2/§3.3/§3.5/§3.6: entorno de la app en `local.properties` (`prod` por defecto, `local` para el backend del PC) y release v1.0 con el APK; resumen y pendientes al día | Marcos (con IA) |
| 2026-12-17 | Cabecera en `main`; §3.2 aclara `local` frente a `prod`; §3.5 servidor en `main` y app probada contra el servidor (sync y unirse a grupo); §6, §10 y §11 sin el «fusionar en `main`» ni «apuntar la app al servidor» (hecho); §9 preparación de la demo con el servidor (o local como alternativa) | Marcos (con IA) |
| 2026-12-17 | §4, §6 y §8: F22–F26 decididas (pestañas del grupo, saldos por persona, historial de pagos, Inicio), pendientes de programar en `dev/marcos` | Marcos (con IA) |
| 2026-12-17 | §4: F27 (foto de perfil opcional en el registro) y orden F22 → F27 → F24 → F25 → F23 → F26 | Marcos (con IA) |
| 2026-12-17 | §3.5, §4 y §6: F27 probado en un móvil real; contra el servidor ya están probados el correo de registro, la subida de fotos por Nginx, crear gasto y registrar pago | Marcos (con IA) |
| 2026-12-17 | §4, §5 y §6: F22–F26 hechas en `dev/marcos` (sin probar en el dispositivo; F26 la programó Opus al agotarse el límite gratuito de DeepSeek); F13 borrar pago hecho en F25; §5 puntos 18–23 para probarlas | Marcos (con IA) |
| 2026-12-17 | §4: F28, B09 y F29 decididos (editar grupo con sus textos, quitar la foto, copropietario); B09 es el primer cambio del backend desde el despliegue | Marcos (con IA) |
| 2026-12-17 | §4, §5 y §7: F22–F26 probadas con dos móviles reales contra el servidor (Marcos y Mark), F28 textos y F29 migración probados, B09 hecho; notificación de pago probada; defectos encontrados (horizontal, refresco tras el JobService, «Pagado por Tú», subtítulo cortado) | Marcos (con IA) |
| 2026-12-17 | §3.5/§3.6: release v1.1 (versionCode 2) con `ClearAccounts.apk` de nombre fijo para que el enlace de descarga directa sirva siempre | Marcos (con IA) |
| 2026-12-17 | §3.5/§3.6: release v1.2 (versionCode 3) con el nuevo icono de F01.7 | Marcos (con IA) |
