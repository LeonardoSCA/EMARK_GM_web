<#
.SYNOPSIS
    Ejecuta un backup lógico de la base de datos Emark GM con pg_dump.

.DESCRIPTION
    Genera un archivo .dump (formato personalizado de PostgreSQL), su checksum
    SHA-256 y metadatos JSON. Después aplica la política de retención.
    Puede ejecutarse manualmente o programarse con el Programador de tareas de
    Windows.

.EXAMPLE
    .\scripts\backup.ps1 -Password "1234"
    .\scripts\backup.ps1 -Server "localhost" -Database "emark_gm_db" -RetentionDays 14
#>
param(
    [string]$Server = "localhost",
    [int]$Port = 5432,
    [string]$Database = "emark_gm_db",
    [string]$User = "postgres",
    [string]$Password = $env:PGPASSWORD,
    [string]$PgDump = "pg_dump",
    [string]$BackupDir = (Join-Path (Split-Path -Parent $PSScriptRoot) "backups"),
    [int]$RetentionDays = 7
)

$ErrorActionPreference = "Stop"

function Write-Log {
    param([string]$Message, [string]$Level = "INFO")
    $line = "{0} [{1}] {2}" -f (Get-Date -Format "yyyy-MM-ddTHH:mm:ssK"), $Level, $Message
    Write-Host $line
    $logDir = Join-Path (Split-Path -Parent $PSScriptRoot) "logs"
    New-Item -ItemType Directory -Force -Path $logDir | Out-Null
    Add-Content -Path (Join-Path $logDir "backup-script.log") -Value $line
}

try {
    if (-not (Get-Command $PgDump -ErrorAction SilentlyContinue)) {
        throw "No se encontró '$PgDump'. Instala las herramientas de PostgreSQL o usa -PgDump con la ruta completa."
    }

    New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null
    $stamp = Get-Date -Format "yyyyMMdd_HHmmss"
    $file = Join-Path $BackupDir "emark_gm_$stamp.dump"

    Write-Log "Iniciando backup database=$Database server=$Server puerto=$Port archivo=$file"

    $oldPassword = $env:PGPASSWORD
    if ($Password) { $env:PGPASSWORD = $Password }
    $env:PGCONNECT_TIMEOUT = "30"

    & $PgDump "--host=$Server" "--port=$Port" "--username=$User" "--dbname=$Database" `
        "--format=custom" "--no-owner" "--no-privileges" "--file=$file"
    if ($LASTEXITCODE -ne 0) {
        throw "pg_dump terminó con código $LASTEXITCODE"
    }
    if (-not (Test-Path $file) -or (Get-Item $file).Length -eq 0) {
        throw "pg_dump finalizó sin generar un archivo válido"
    }

    $hash = (Get-FileHash -Path $file -Algorithm SHA256).Hash.ToLower()
    "$hash  $(Split-Path -Leaf $file)" | Set-Content -Path "$file.sha256" -Encoding UTF8

    $size = (Get-Item $file).Length
    $metadata = [ordered]@{
        aplicacion = "emark-gm"
        fecha = (Get-Date).ToString("o")
        baseDatos = $Database
        servidor = $Server
        puerto = $Port
        archivo = (Split-Path -Leaf $file)
        tamanoBytes = $size
        sha256 = $hash
        formato = "pg_dump-custom"
        origen = "script-backup.ps1"
    }
    $metadata | ConvertTo-Json -Depth 4 | Set-Content -Path "$file.json" -Encoding UTF8

    Write-Log "Backup completado archivo=$file tamanoBytes=$size sha256=$hash"

    $limit = (Get-Date).AddDays(-[Math]::Abs($RetentionDays))
    $oldFiles = Get-ChildItem -Path $BackupDir -File |
        Where-Object { $_.Name -like "emark_gm_*.dump*" -and $_.LastWriteTime -lt $limit }
    foreach ($old in $oldFiles) {
        Remove-Item -Path $old.FullName -Force
        Write-Log "Backup antiguo eliminado archivo=$($old.Name) retencionDias=$RetentionDays"
    }

    if ($null -ne $oldPassword) { $env:PGPASSWORD = $oldPassword } else { Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue }
    exit 0
}
catch {
    Write-Log "Backup falló: $($_.Exception.Message)" "ERROR"
    exit 1
}
