# CLAUDE.md

Las reglas del proyecto son las mismas para todos los agentes y están en `AGENTS.md`:

@AGENTS.md

## Solo para Claude Code

- Las skills del proyecto están en `.claude/skills/` y son una copia de `.agents/skills/`. Si hay que cambiar una, se edita en `.agents/skills/` y se ejecuta `scripts/sync-skills.ps1` (o `scripts/sync-skills.sh`).
- Los permisos compartidos están en `.claude/settings.json`. Tus ajustes personales van en `.claude/settings.local.json`, que no se sube a git.
- `git branch …` pide confirmación: para saber en qué rama estás usa `git status` o `git rev-parse --abbrev-ref HEAD`.
