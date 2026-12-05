# ClearAccounts

Aplicación Android para registrar gastos personales y dividir gastos compartidos con amigos, pareja, compañeros de piso o de viaje.

Proyecto de la asignatura *Programming for Mobile Devices* (UPM, curso 2026-27) — Grupo 08.

## Documentación

| Documento | Para qué |
|---|---|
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
4. En `local.properties` (no se sube a git) añade la URL del backend: `clearaccounts.apiBaseUrl=http://10.0.2.2:8080/`.
5. Compila: `.\gradlew.bat assembleDebug`.

## Estructura

| Carpeta | Contenido |
|---|---|
| `app/` | App Android (Java + XML) |
| `backend/` | Backend Spring Boot + PostgreSQL (lo añade Marcos) |
| `docs/` | Documentación viva del proyecto |
| `.agents/skills/` | Skills para los agentes (copia en `.claude/skills/`) |
| `.githooks/`, `scripts/` | Hooks de git compartidos y scripts de ayuda |

## Equipo

Marcos (backend) · chrysler (base común Android) · ivan
