# Git y agentes de IA — ClearAccounts

> **Documento vivo.** Cómo trabajamos con git, GitHub y los agentes de IA. Si cambiáis el flujo, actualizadlo aquí y en el [historial](#10-historial-de-cambios).

## 1. Ramas

| Rama | De quién | Para qué |
|---|---|---|
| `main` | Todos | La app final. Solo cambia mediante Pull Request. Es lo que se entrega |
| `dev/marcos` | Marcos | Backend (`backend/`) y sus tareas |
| `dev/chrysler` | chrysler | Base común (F01) y sus tareas |
| `dev/ivan` | ivan | Sus tareas |

Nadie (ni persona ni agente) hace commit directamente en `main` ni sube cambios a la rama de otro. Los hooks de git lo impiden (§4).

## 2. Puesta en marcha (una vez)

```powershell
git clone https://github.com/dechrysler/ClearAccounts.git   # si ya lo tienes: git fetch origin
cd ClearAccounts
git switch dev/<tu-nombre>                                    # p. ej. dev/ivan
powershell -ExecutionPolicy Bypass -File scripts/setup-dev.ps1 -Branch dev/<tu-nombre>
```

En macOS o Linux, el último paso es `sh scripts/setup-dev.sh dev/<tu-nombre>`.

El script activa los hooks del equipo (`core.hooksPath = .githooks`) y apunta cuál es tu rama (`clearaccounts.mybranch`). Después elige en `local.properties` (no se sube) a qué backend se conecta la app: sin poner nada (o `clearaccounts.backend=prod`) usa el servidor `https://api-clearaccounts.marcoszhou.dev/`; con `clearaccounts.backend=local` usa el backend de tu PC (`http://10.0.2.2:8080/` en el emulador).

**El backend en local** (para desarrollar y probar cambios sin tocar el servidor; ver [`estado-del-proyecto.md`](estado-del-proyecto.md)): con Docker Desktop abierto,

```powershell
cd backend
Copy-Item .env.example .env      # solo la primera vez: rellena DB_PASSWORD y JWT_SECRET
docker compose up -d --build     # PostgreSQL + Mailpit + backend en http://localhost:8080
```

El código del registro llega a Mailpit (<http://localhost:8025>). Si el puerto 5432 está ocupado, `DB_HOST_PORT=5433` en `backend/.env`. Si pruebas tu backend en un **móvil real por USB**, en `local.properties` pon `clearaccounts.backend=local` y `clearaccounts.apiBaseUrl=http://localhost:8080/` y ejecuta `adb reverse tcp:8080 tcp:8080` (hay que repetirlo si se desconecta el cable). En Android 17 hay que aceptar el permiso de red local («dispositivos cercanos»). Más detalle en [`estado-del-proyecto.md` §3](estado-del-proyecto.md#3-cómo-arrancar-todo-en-local).

## 3. Flujo de trabajo

1. **Al empezar el día**, trae lo último de `main` a tu rama y compila:
   ```bash
   git switch dev/<tu-nombre>
   git fetch origin
   git merge origin/main
   ```
   Si hay conflictos, resuélvelos en tu rama (Android Studio → Git → Resolve Conflicts). Si no sabes de quién es un cambio, pregunta en el grupo.
2. **Una funcionalidad cada vez** (IDs en la [especificación, §8](especificacion-funcional.md#8-mapa-de-funcionalidades)).
3. **Commit antes de cada prompt** (consejo del profesor): si el agente rompe algo, vuelves atrás.
4. **Al terminar la funcionalidad**:
   - repasa la lista de la skill `preparar-pr` (o pídesela al agente);
   - `git push origin dev/<tu-nombre>`;
   - en GitHub, abre un Pull Request de `dev/<tu-nombre>` a `main` con un título como `F04: Lista de gastos`;
   - cuando el CI esté en verde, **lo fusionas tú** (no hace falta revisión);
   - avisa en el grupo para que todos hagan el paso 1.
5. **Mensajes de commit**: libres pero nunca vacíos. Mejor si empiezan por el ID: `F04: lista de gastos con imágenes`.

### Archivos que tocamos todos

`AndroidManifest.xml`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `res/values/strings.xml`, `colors.xml`, `themes.xml`, `ClearAccountsContract`, `ClearAccountsDbHelper`, `ApiService`, `RetrofitClient` y `docs/modelo-datos-y-api.md`.
- Cambios pequeños, sin reordenar ni reformatear lo que ya hay.
- En `strings.xml`, agrupa tus textos bajo un comentario con el ID (`<!-- F04 -->`).
- Fusiona tu PR pronto: cuanto más tiempo vive una rama sin fusionar, más conflictos.

## 4. Barreras técnicas

- **Hooks de git** (`.githooks/`, se activan con el script de §2):
  - `pre-commit`: rechaza commits en `main`.
  - `commit-msg`: rechaza mensajes vacíos.
  - `pre-push`: rechaza subir a `main` y a cualquier rama que no sea la tuya.

  Se pueden saltar con `--no-verify`. Los agentes lo tienen prohibido y vosotros no deberíais hacerlo.
- **Permisos de los agentes**: los comandos de git que cambian algo piden confirmación, y `push --force`, `--no-verify` y subir a `main` están bloqueados (detalles en §6). Estas reglas comparan el texto del comando, así que no son infalibles (`git -C . push` se las salta); por eso también están los hooks.
- **CI (GitHub Actions)**: cada push y cada Pull Request compilan la app y pasan los tests (`.github/workflows/ci.yml`). El backend se compila cuando exista `backend/pom.xml`.
- **Opcional, la única barrera total**: proteger `main` en GitHub (gratis en repos públicos). Solo puede hacerlo el dueño del repo (chrysler): *Settings → Rules → Rulesets → New branch ruleset* → rama `main` → «Require a pull request before merging» y «Block force pushes».

## 5. Cómo pedirle trabajo a un agente

Las reglas que siguen los agentes están en [`AGENTS.md`](../AGENTS.md). El profesor recomienda escribir cada petición como una especificación con 4 partes:

```text
Funcionalidad: F04 — Lista de gastos con imágenes y filtros
Dónde: ui/main/ExpensesFragment, ui/expense/ExpenseAdapter, res/layout/fragment_expenses.xml e item_expense.xml
Qué: ListView personalizado con imagen (ticket o icono de categoría), concepto, fecha e importe;
     búsqueda por concepto y filtros por mes, categoría y tipo. Al pulsar una fila se abre ExpenseDetailActivity.
Límites: solo Java + XML; no toques otras pantallas; sin dependencias nuevas; usa ExpenseRepository e ImageLoader.
Verificación: compila; con los datos de prueba se ven los gastos con imagen; los filtros funcionan; explícame cómo probarlo.
```

El agente te hará preguntas y te explicará el plan antes de programar. Cuando termine: **revisa el diff, entiéndelo y pruébalo**. El profesor lo resume así: «La IA escribe más rápido. Tú sigues respondiendo del código» y «no aceptes lo que no sabrías explicar».

## 6. Configuración de cada agente

| Agente | Instrucciones | Skills | Permisos de git |
|---|---|---|---|
| Claude Code | `CLAUDE.md` (importa `AGENTS.md`) | `.claude/skills/` | `.claude/settings.json` (los ajustes personales van en `.claude/settings.local.json`, que no se sube) |
| OpenCode (2.x) | `AGENTS.md` | `.agents/skills/` (también lee `.claude/skills/`; si se repite una skill, usa la de `.agents/`) | `opencode.jsonc` (`permissions` y `policies`) |
| Codex CLI | `AGENTS.md` | `.agents/skills/` | `.codex/rules/git.rules`. Solo se aplica si marcas el proyecto como de confianza |
| Gemini CLI | `AGENTS.md` (gracias a `.gemini/settings.json`) | `.agents/skills/` | `.gemini/policies/clearaccounts-git.toml`. **Cópialo a `~/.gemini/policies/`**: Gemini CLI todavía no carga políticas del proyecto |
| Agentes de Android Studio | `AGENTS.md` | `.agents/skills/` | Ajustes del IDE |

Comprobaciones rápidas:
- Codex: `codex execpolicy check --pretty --rules .codex/rules/git.rules -- git push -f` debería decir `forbidden`.
- Gemini: dentro de Gemini CLI, `/policies list` muestra las reglas cargadas.

> **Los agentes no deben usar `/init`** (ni el equivalente que genere o reescriba instrucciones al abrir el repo): crearía un `AGENTS.md`/`CLAUDE.md` propio y pisaría las reglas del equipo. Las instrucciones ya están en [`AGENTS.md`](../AGENTS.md). Tampoco crees skills o MCPs nuevos por iniciativa propia.

## 7. Skills del proyecto

| Skill | Cuándo |
|---|---|
| `patrones-android` | Antes de escribir código Android: red, SQLite, listas, imágenes, JobService, notificaciones, fragments, compartir, permisos, cámara y sesión |
| `preparar-pr` | Antes de abrir un Pull Request |
| `backend-spring` | Antes de tocar `backend/` |

Se editan en `.agents/skills/` y después se copian a `.claude/skills/` con `scripts/sync-skills.ps1` (o `.sh`).

## 8. MCPs y herramientas opcionales

**Ninguna es obligatoria** y su configuración no se sube al repo: cada uno decide si la usa. El agente puede sugerirlas cuando vengan bien.

| Herramienta | Para qué | A tener en cuenta | Instalación (ejemplos) |
|---|---|---|---|
| Context7 | Documentación al día de Retrofit, AndroidX, Spring Boot… para que el agente no se invente APIs | Gratis con límite de uso; mejor con API key | `npx ctx7 setup --claude` o `npx ctx7 setup --opencode` (Node ≥ 22.13) |
| Android CLI (Google) | El agente compila, instala, abre el emulador, lee la pantalla y busca en la documentación oficial de Android | Herramienta nueva. Elegid esta **o** mobile-mcp, no las dos | `winget install --id Google.AndroidCLI` y `android init`. Plugin de Claude Code: `claude plugin marketplace add android/android-cli-plugin` y `claude plugin install android-cli@android-cli-plugin` |
| mobile-mcp | Controlar el emulador o el móvil por adb: toques, capturas y logcat. Sirvió para probar la app en el emulador (Pixel 10 Pro XL, Android 17) | Necesita Node 20+ y `adb` en el PATH. Envía telemetría salvo con `MOBILEMCP_DISABLE_TELEMETRY=1` (desactivada en la instalación de Marcos). A veces no acierta al pulsar por `ref` en filas de `ListView`: usar coordenadas | `claude mcp add mobile-mcp -- npx -y @mobilenext/mobile-mcp@latest` (Marcos lo tiene en la configuración global de OpenCode) |
| GitHub MCP (solo lectura) | Leer issues y Pull Requests desde el agente | Usar la URL `/readonly` y un token con permisos mínimos. No sustituye a las barreras de §4 | `claude mcp add --transport http github https://api.githubcopilot.com/mcp/readonly -H "Authorization: Bearer <TOKEN>"` |
| Postman | Colección de la API y un servidor de simulación del backend para trabajar antes de que esté listo | Útil sobre todo para Marcos | Ya lo tiene Marcos en OpenCode |

## 9. Entrega

Moodle pide un ZIP con el contenido de la carpeta `main` del proyecto (`app/src/main`) y la presentación. Desde la raíz del repo, con `main` actualizado:

```powershell
Compress-Archive -Path app\src\main\* -DestinationPath ClearAccounts-Grupo08.zip
```

**PENDIENTE**: confirmar en el foro si hay que añadir también `app/build.gradle.kts` y `gradle/libs.versions.toml` (las dependencias están ahí).

## 10. Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-05 | Primera versión | Marcos (con IA) |
| 2026-12-17 | §2 arranque del backend en local (Docker) y móvil real con `adb reverse`; §6 los agentes no usan `/init`; §8 mobile-mcp (telemetría desactivada y toques por coordenadas en `ListView`) | Marcos (con IA) |
| 2026-12-17 | §2: entorno de la app en `local.properties` (`prod` por defecto, `local` para el backend del PC); el backend local es para desarrollar, el servidor ya existe | Marcos (con IA) |
