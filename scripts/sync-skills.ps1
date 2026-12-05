<#
.SYNOPSIS
    Copia las skills de .agents/skills (la fuente) a .claude/skills (la copia que lee Claude Code).
    Ejecútalo cada vez que cambies una skill.
#>
$ErrorActionPreference = 'Stop'
$root = git rev-parse --show-toplevel
$source = Join-Path $root '.agents/skills'
$target = Join-Path $root '.claude/skills'

if (Test-Path $target) { Remove-Item $target -Recurse -Force }
Copy-Item $source $target -Recurse

Write-Host "Skills copiadas de .agents/skills a .claude/skills."
