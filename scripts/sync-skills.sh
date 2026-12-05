#!/bin/sh
# Copia las skills de .agents/skills (la fuente) a .claude/skills (la copia que lee Claude Code).
# Ejecútalo cada vez que cambies una skill: sh scripts/sync-skills.sh

set -e
cd "$(git rev-parse --show-toplevel)"

rm -rf .claude/skills
cp -R .agents/skills .claude/skills

echo "Skills copiadas de .agents/skills a .claude/skills."
