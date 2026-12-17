# AGENTS.md — Reglas para los agentes de IA de ClearAccounts

> Lo leen todos los agentes del equipo: Claude Code (a través de `CLAUDE.md`), OpenCode, Codex, Gemini y los agentes de Android Studio. Es la **única** fuente de reglas: si una regla cambia, se cambia aquí.

## 1. El proyecto

- **ClearAccounts**: app Android en **Java + XML** para registrar gastos personales y dividir gastos en grupos. Backend propio en `backend/` (Spring Boot + PostgreSQL).
- Proyecto de la asignatura *Programming for Mobile Devices* (UPM, curso 2026-27, Grupo 08). **Entrega: 17/12/2026 a las 23:59**, con un ZIP del contenido de `app/src/main` y la presentación. **Defensa: viernes 18/12/2026 a las 12:15** (Hemiciclo 1003; ≤ 10 min con demo). Estado general, probado/no probado y guion en [`docs/estado-del-proyecto.md`](docs/estado-del-proyecto.md).
- Equipo y ramas: Marcos → `dev/marcos` (backend) · chrysler → `dev/chrysler` (base común, F01) · ivan → `dev/ivan` (base común F01.1–F01.5, backend B03–B05).
- No es un producto final: prioriza código **sencillo, correcto y explicable**.
- **Backend (17/12/2026):** cada uno lo arranca en local con Docker y **también está desplegado** en `https://api-clearaccounts.marcoszhou.dev` (B08, ver [`docs/backend-guia.md` §9](docs/backend-guia.md#9-despliegue-en-el-servidor-b08)). **La app apunta por defecto al servidor** (`clearaccounts.backend=prod` en `local.properties`); para el backend local, `clearaccounts.backend=local`. No cambies el entorno por defecto sin que Marcos lo decida.

Antes de trabajar, lee lo que corresponda:

| Documento | Contenido |
|---|---|
| [`docs/estado-del-proyecto.md`](docs/estado-del-proyecto.md) | **Léeme primero**: estado actual, arranque en local, qué está probado y qué no, rúbrica → clases y guion de demo |
| [`docs/especificacion-funcional.md`](docs/especificacion-funcional.md) | Qué hace la app, reglas de negocio y **mapa de funcionalidades** (IDs `F..` y `B..`) |
| [`docs/arquitectura.md`](docs/arquitectura.md) | Paquetes, capas, hilos, sincronización y patrones del curso |
| [`docs/modelo-datos-y-api.md`](docs/modelo-datos-y-api.md) | Tablas, JSON y endpoints: el contrato entre backend y app |
| [`docs/git-y-agentes.md`](docs/git-y-agentes.md) | Ramas, flujo de trabajo, configuración de agentes y MCPs |
| [`docs/tareas/`](docs/tareas/) | Encargos concretos (p. ej. [`F01-base-comun.md`](docs/tareas/F01-base-comun.md), [`F22-F26-grupo-saldos-pagos.md`](docs/tareas/F22-F26-grupo-saldos-pagos.md) y [`cambios-de-marcos-para-chrysler.md`](docs/tareas/cambios-de-marcos-para-chrysler.md)) |

## 2. Reglas de trabajo (obligatorias)

1. **Una sola funcionalidad cada vez.** Trabaja únicamente en la funcionalidad que te pidan (un ID del mapa, p. ej. `F04`, o una subtarea como `F01.3`). Si te piden varias, algo sin ID o algo ambiguo, **para y pregunta**. Nunca implementes la app entera ni adelantes otras funcionalidades.
2. **Pregunta antes de programar.** Antes de escribir código: (1) resume lo que has entendido; (2) **haz las preguntas necesarias** sobre la implementación, con opciones y sus pros y contras; (3) propón un plan con los archivos que vas a crear o modificar. **Espera** la respuesta y la aprobación. Si de verdad no tienes dudas, dilo y pide igualmente que aprueben el plan.
3. **Comenta todo en español.** Javadoc en cada clase y en cada método público explicando qué hace y **por qué**, y comentarios en las líneas importantes explicando los conceptos de Android (hilos, ciclo de vida, Intents, JobScheduler…). El equipo tiene que poder entenderlo y defenderlo.
   - **Backend:** cada concepto general (BCrypt, JWT, `@Service`, `@Transactional`, cadena de filtros…) se explica **una sola vez** en el glosario de [`docs/backend-guia.md`](docs/backend-guia.md); cada regla de negocio, en el Javadoc del método que la aplica. En el código, Javadoc corto (qué hace la clase o el método y por qué) y comentarios de línea solo para decisiones que no se ven en el código. No copies en comentarios los mensajes de error, los valores de configuración ni la historia de git: se desactualizan.
4. **Explica todo lo que haces** al terminar, con el formato de la sección 7.
5. **Compila y prueba.** Al terminar ejecuta `.\gradlew.bat assembleDebug testDebugUnitTest` (y `.\mvnw.cmd test` dentro de `backend/` si lo has tocado), corrige los errores y da el resultado **real**. Nunca digas que algo funciona sin haberlo comprobado.
6. **Solo lo que te piden.** No borres, reescribas ni «mejores» código que no forma parte de la funcionalidad, ni reformatees archivos enteros. Si ves un problema fuera de tu tarea, coméntalo en vez de arreglarlo.
7. **Documentación viva.** Si tu cambio modifica algo de `docs/` (un campo de la API, una regla, un nombre de clase), actualiza el documento **en el mismo cambio** y añade una línea a su «Historial de cambios». Lo marcado como **PENDIENTE** no se implementa hasta que el equipo lo decida.
8. **Dependencias**:
   - **App Android**: solo las aprobadas en [`docs/arquitectura.md` §2](docs/arquitectura.md#dependencias-aprobadas). Para cualquier otra, pregunta antes (regla del profesor).
   - **Backend (`backend/`)**: se pueden usar librerías y herramientas ya hechas del ecosistema Spring/Java (Spring Security, starters de Spring Boot…) en lugar de programarlo a mano. Que sean conocidas y mantenidas, y apúntalas en [`docs/arquitectura.md` §13](docs/arquitectura.md#13-backend-propuesta-de-marcos) explicando para qué sirven.
9. **No inventes.** Si no estás seguro de que una API, un método o una versión existen, dilo y compruébalo (documentación oficial, o Context7 si está instalado). Antes de crear un modelo, mira el JSON real del backend.
10. **Código explicable.** «La IA escribe más rápido. Tú sigues respondiendo del código» (el profesor). Prefiere lo simple y didáctico a lo ingenioso.

## 3. Git (obligatorio)

- **Al empezar**, ejecuta `git status` y `git rev-parse --abbrev-ref HEAD`:
  - Tienes que estar en la rama personal de quien te habla (`dev/marcos`, `dev/chrysler` o `dev/ivan`). Si estás en `main` o en la rama de otra persona, **para y avisa**.
  - Si hay cambios sin commitear, **para** y propón hacer un commit antes de empezar (el profesor recomienda un commit antes de cada prompt).
- Sin pedir permiso solo puedes usar **comandos de lectura**: `status`, `diff`, `log`, `show`, `rev-parse`, `ls-files` y `blame`.
- **Cualquier comando que cambie algo en git necesita el consentimiento explícito del humano en ese momento**: `add`, `commit`, `push`, `pull`, `fetch`, `merge`, `rebase`, `switch`/`checkout`, `branch`, `stash`, `reset`, `restore`, `revert`, `cherry-pick`, `tag`, `config`, `clean`, `rm`, `mv`. Di exactamente qué comando vas a ejecutar y espera el «sí».
- **Nunca**: commit en `main`, push a `main`, `push --force`, `--no-verify`, reescribir la historia, ni tocar o borrar ramas ajenas. No intentes saltarte las barreras (`git -C`, `sh -c`, alias…): si algo está bloqueado, explícale al humano por qué lo necesitas.
- Mensajes de commit: libres pero **nunca vacíos**; mejor si empiezan por el ID (`F04: lista de gastos con imágenes`).
- El repo es **público**: nunca subas secretos (`local.properties`, `.env`, contraseñas, tokens, keystores, IP o credenciales del servidor).

## 4. Stack y reglas técnicas

- **Solo Java** (compatibilidad 11). **Nada de Kotlin ni Jetpack Compose.** Layouts en XML; AndroidX `AppCompatActivity` y `Fragment`; `findViewById` y listeners con lambdas.
- Paquete `es.upm.clearaccounts` · minSdk 30 · compileSdk y targetSdk 37.
- Nombres de clases, métodos y variables en **inglés**; textos de la app en `res/values/strings.xml` (en **español**); comentarios en **español**.
- Sigue los patrones del curso (plantillas en la skill `patrones-android`):
  - Retrofit + Gson con un `RetrofitClient` único.
  - SQLite con Contract → DbHelper → DAO → Repositorio.
  - `ListView` + `BaseAdapter` + `ViewHolder`.
  - `ExecutorService` y resultado en el hilo principal.
  - `JobService` + `JobUtils`.
  - `NotificationHandler` con canales.
  - `FragmentContainerView` + `replace`.
  - `registerForActivityResult` para permisos, cámara y galería.
- **Prohibido**:
  - SQL fuera de los DAOs (nunca en Activities o Fragments).
  - Red o base de datos en el hilo principal, y descargar imágenes dentro de `getView()`.
  - `double` o `float` para dinero: usa céntimos en `long`.
  - Textos de la interfaz escritos en el código Java o en el XML: van en `strings.xml`.
  - HTTP sin cifrar salvo `10.0.2.2` y `localhost` (solo con `clearaccounts.backend=local`; el entorno por defecto, `prod`, usa HTTPS); guardar contraseñas o tokens en texto claro (la sesión cifrada va con Android Keystore).
  - WorkManager (la rúbrica exige JobService), RecyclerView en las listas de la rúbrica, Room y AsyncTask.
- **Backend (desde B08):** se desarrolla y prueba en local (`docker compose up -d --build` en `backend/`); el servidor solo lo actualiza Marcos. Columnas nuevas con `null` o valor por defecto, sin renombrar ni borrar columnas, y toda variable de entorno nueva también en `.env.example` y `docker-compose.prod.yml`. Detalle en [`docs/backend-guia.md` §9.1](docs/backend-guia.md#91-cambiar-el-backend-sin-romper-el-servidor).
- Tests JUnit obligatorios para la lógica de `domain/` (repartos, saldos, dinero).

## 5. Archivos compartidos (cuidado con los conflictos)

`AndroidManifest.xml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `res/values/strings.xml`, `colors.xml`, `themes.xml`, `ClearAccountsContract`, `ClearAccountsDbHelper`, `ApiService`, `RetrofitClient` y `docs/modelo-datos-y-api.md` los tocan todos. Si tu tarea necesita cambiarlos:
- anúncialo en el plan;
- haz el cambio mínimo, sin reordenar ni reformatear;
- en `strings.xml`, agrupa tus textos bajo un comentario con el ID (`<!-- F04 -->`).

## 6. Comandos

| Para | Windows (PowerShell) | macOS / Linux |
|---|---|---|
| Compilar | `.\gradlew.bat assembleDebug` | `./gradlew assembleDebug` |
| Tests unitarios | `.\gradlew.bat testDebugUnitTest` | `./gradlew testDebugUnitTest` |
| Lint (opcional) | `.\gradlew.bat lintDebug` | `./gradlew lintDebug` |
| Backend en local (Docker) | `cd backend; Copy-Item .env.example .env; docker compose up -d --build` | `cd backend; cp .env.example .env; docker compose up -d --build` |
| Backend: base de datos (solo desarrollo con Maven) | `docker compose up -d postgres mailpit` (en `backend/`) | igual |
| Backend: arrancar con Maven / tests | `.\mvnw.cmd spring-boot:run` / `.\mvnw.cmd test` | `./mvnw spring-boot:run` / `./mvnw test` |
| Forzar el JobService (demo) | `adb shell cmd jobscheduler run -f es.upm.clearaccounts 1001` | igual |
| Móvil real por USB | `adb reverse tcp:8080 tcp:8080` (con `clearaccounts.backend=local` y `clearaccounts.apiBaseUrl=http://localhost:8080/` en `local.properties`) | igual |

El arranque detallado del backend en local (`.env`, Swagger, Mailpit, visión en el emulador y móvil real) está en [`docs/estado-del-proyecto.md` §3](docs/estado-del-proyecto.md#3-cómo-arrancar-todo-en-local).

## 7. Formato de la respuesta final

```markdown
## <ID> — <nombre de la funcionalidad>
**Qué he hecho:** …
**Archivos:** creados y modificados, una línea por archivo explicando para qué.
**Cómo funciona:** explicación paso a paso con los conceptos de Android implicados.
**Cómo probarlo:** pasos concretos en el emulador o el móvil.
**Requisito de la rúbrica que cubre:** …
**Compilación y tests:** resultado real de los comandos.
**Documentación actualizada:** … (o «ninguna»).
**Dudas o pendientes:** …
**Commit propuesto:** `F04: …` → ¿lo hago? (y espera el sí)
```

## 8. Cómo te van a pedir el trabajo

El profesor recomienda escribir cada petición con 4 partes: **Dónde** (archivos y clases), **Qué** (comportamiento), **Límites** (qué no tocar) y **Verificación** (cómo saber que está bien). Si a la petición le falta alguna, pregunta antes de empezar. Hay un ejemplo en [`docs/git-y-agentes.md` §5](docs/git-y-agentes.md#5-cómo-pedirle-trabajo-a-un-agente).

## 9. Skills del proyecto

| Skill | Úsala cuando |
|---|---|
| `patrones-android` | Vayas a escribir código Android (red, SQLite, listas, imágenes, JobService, notificaciones, fragments, compartir, permisos, cámara, sesión) |
| `backend-spring` | Vayas a tocar `backend/` |
| `preparar-pr` | El humano quiera abrir un Pull Request |

Están en `.agents/skills/`, con una copia para Claude Code en `.claude/skills/`.

## 10. Herramientas opcionales (MCPs)

Ninguna es obligatoria. Si crees que una ayudaría (p. ej. Context7 para consultar la documentación de una librería, o la Android CLI o mobile-mcp para comprobar una pantalla en el emulador), **sugiérela** explicando para qué sirve y qué cuesta, y **nunca la instales ni la configures sin permiso**. La lista y cómo instalarlas están en [`docs/git-y-agentes.md` §8](docs/git-y-agentes.md#8-mcps-y-herramientas-opcionales).

## 11. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Fecha de defensa (18/12 12:15), enlace a `docs/estado-del-proyecto.md`, reparto real de F01/B03–B05, decisión de backend solo en local (B08 pendiente), comandos de Docker en local y `adb reverse` para móvil USB | Marcos (con IA) |
| 2026-12-17 | B08 desplegado en `https://api-clearaccounts.marcoszhou.dev`; la app sigue en local | Marcos (con IA) |
| 2026-12-17 | §4: reglas para cambiar el backend desde B08 (desarrollo local, despliegue solo por Marcos, columnas y variables) | Marcos (con IA) |
| 2026-12-17 | La app apunta por defecto al servidor (`clearaccounts.backend=prod`; `local` para el backend del PC); release v1.0 con APK | Marcos (con IA) |
| 2026-12-17 | §1: enlace al encargo F22–F26 en `docs/tareas/` | Marcos (con IA) |
