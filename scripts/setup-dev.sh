#!/bin/sh
# Configura tu copia local de ClearAccounts: activa los hooks de git del equipo y guarda cuál es tu rama.
# Uso: sh scripts/setup-dev.sh dev/<tu-nombre>

set -e

case "$1" in
  dev/marcos|dev/chrysler|dev/ivan) branch="$1" ;;
  *)
    echo "Uso: sh scripts/setup-dev.sh dev/marcos|dev/chrysler|dev/ivan" >&2
    exit 1
    ;;
esac

cd "$(git rev-parse --show-toplevel)"

# Usa los hooks de la carpeta .githooks del repo (pre-commit, commit-msg y pre-push).
git config core.hooksPath .githooks
# Guarda tu rama: el hook pre-push solo te deja subir a ella.
git config clearaccounts.mybranch "$branch"
chmod +x .githooks/* 2>/dev/null || true

echo "Hooks activados (core.hooksPath = .githooks)."
echo "Tu rama es: $branch"

current=$(git rev-parse --abbrev-ref HEAD)
if [ "$current" != "$branch" ]; then
  echo "Ojo: ahora estás en '$current'. Cambia a tu rama con: git switch $branch"
fi
