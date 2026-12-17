# ClearAccounts

Aplicación Android para registrar gastos personales y dividir gastos compartidos con amigos, pareja, compañeros de piso o de viaje.

Proyecto de la asignatura *Programming for Mobile Devices* (UPM, curso 2026-27) — Grupo 08.

## Documentación

| Documento | Para qué |
|---|---|
| [Estado del proyecto](docs/estado-del-proyecto.md) | **Léeme primero**: qué está hecho y probado, cómo arrancar todo en local, qué falta y guion de demo |
| [Especificación funcional](docs/especificacion-funcional.md) | Qué hace la app, reglas de negocio, mapa de funcionalidades y calendario |
| [Arquitectura y patrones](docs/arquitectura.md) | Cómo está construido el código |
| [Modelo de datos y API](docs/modelo-datos-y-api.md) | Contrato entre el backend y la app |
| [Git y agentes](docs/git-y-agentes.md) | Ramas, flujo de trabajo, agentes de IA y MCPs |
| [AGENTS.md](AGENTS.md) | Reglas que siguen los agentes de IA (Claude Code las lee a través de [CLAUDE.md](CLAUDE.md)) |

## Puesta en marcha

1. Clona el repo y cambia a tu rama: `git switch dev/<tu-nombre>`.
2. Activa los hooks del equipo (una vez):
   `powershell -ExecutionPolicy Bypass -File scripts/setup-dev.ps1 -Branch dev/<tu-nombre>`
   (macOS/Linux: `sh scripts/setup-dev.sh dev/<tu-nombre>`).
3. Abre la carpeta en Android Studio.
4. En `local.properties` (no se sube a git) añade la URL del backend: `clearaccounts.apiBaseUrl=http://10.0.2.2:8080/` (ya es el valor por defecto para el emulador). Para un móvil real por USB: `http://localhost:8080/` y `adb reverse tcp:8080 tcp:8080`.
5. Compila: `.\gradlew.bat assembleDebug`.
6. **Backend en local** (Docker Desktop abierto). La app apunta aquí por defecto:
   ```powershell
   cd backend
   Copy-Item .env.example .env      # rellena DB_PASSWORD y JWT_SECRET
   docker compose up -d --build     # PostgreSQL + Mailpit + backend en http://localhost:8080
   ```
   Comprueba `http://localhost:8080/api/health`, Swagger en `http://localhost:8080/swagger-ui.html` y el correo de registro en Mailpit (`http://localhost:8025`). En Android 17, acepta el permiso de red local.

El backend también está desplegado en **https://api-clearaccounts.marcoszhou.dev** (B08), aunque la app todavía no apunta ahí: para probarlo, pon `clearaccounts.apiBaseUrl=https://api-clearaccounts.marcoszhou.dev/` en `local.properties`.

Más detalle (tests, móvil real, forzar el JobService, servidor) en [estado-del-proyecto.md §3](docs/estado-del-proyecto.md#3-cómo-arrancar-todo-en-local).

## Estructura

| Carpeta | Contenido |
|---|---|
| `app/` | App Android (Java + XML) |
| `backend/` | Backend Spring Boot + PostgreSQL (B01–B07; en local con Docker y desplegado en el servidor, B08) |
| `docs/` | Documentación viva del proyecto |
| `.agents/skills/` | Skills para los agentes (copia en `.claude/skills/`) |
| `.githooks/`, `scripts/` | Hooks de git compartidos y scripts de ayuda |

## Equipo

Marcos (backend) · chrysler (base común Android, F01.6–F01.7 y pantallas de acceso/grupo) · ivan (base común F01.1–F01.5 y backend B03–B05). Reparto y estado por funcionalidad en [estado-del-proyecto.md §4](docs/estado-del-proyecto.md#4-funcionalidades-y-estado).

## Historial de cambios

| Fecha | Cambio | Quién |
|---|---|---|
| 2026-12-17 | Enlace a `docs/estado-del-proyecto.md`, arranque del backend en local (Docker) y móvil real por USB, reparto real del equipo | Marcos (con IA) |
