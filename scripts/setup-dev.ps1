<#
.SYNOPSIS
    Configura tu copia local de ClearAccounts: activa los hooks de git del equipo y guarda cuál es tu rama.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts/setup-dev.ps1 -Branch dev/ivan
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('dev/marcos', 'dev/chrysler', 'dev/ivan')]
    [string]$Branch
)

$ErrorActionPreference = 'Stop'
Set-Location (git rev-parse --show-toplevel)

# Usa los hooks de la carpeta .githooks del repo (pre-commit, commit-msg y pre-push).
git config core.hooksPath .githooks
# Guarda tu rama: el hook pre-push solo te deja subir a ella.
git config clearaccounts.mybranch $Branch

Write-Host "Hooks activados (core.hooksPath = .githooks)."
Write-Host "Tu rama es: $Branch"

$current = git rev-parse --abbrev-ref HEAD
if ($current -ne $Branch) {
    Write-Host "Ojo: ahora estás en '$current'. Cambia a tu rama con: git switch $Branch" -ForegroundColor Yellow
}
