<#
.SYNOPSIS
    Restaura un backup de Emark GM generado con backup.ps1 o pg_dump.

.DESCRIPTION
    ADVERTENCIA: pg_restore con --clean elimina y recrea los objetos de la base
    de datos destino. Verifica el checksum antes de restaurar y solicita -Force
    para confirmar la operación.

.EXAMPLE
    .\scripts\restore.ps1 -BackupFile ".\backups\emark_gm_20261205_020000.dump" -Password "1234" -Force
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile,
    [string]$Server = "localhost",
    [int]$Port = 5432,
    [string]$Database = "emark_gm_db",
    [string]$User = "postgres",
    [string]$Password = $env:PGPASSWORD,
    [string]$PgRestore = "pg_restore",
    [switch]$Force
)

$ErrorActionPreference = "Stop"

function Write-Log {
    param([string]$Message, [string]$Level = "INFO")
    $line = "{0} [{1}] {2}" -f (Get-Date -Format "yyyy-MM-ddTHH:mm:ssK"), $Level, $Message
    Write-Host $line
    $logDir = Join-Path (Split-Path -Parent $PSScriptRoot) "logs"
    New-Item -ItemType Directory -Force -Path $logDir | Out-Null
    Add-Content -Path (Join-Path $logDir "restore-script.log") -Value $line
}

try {
    if (-not (Test-Path $BackupFile)) {
        throw "No existe el archivo de backup: $BackupFile"
    }
    if (-not $Force) {
        throw "Restauración cancelada. Repite con -Force para confirmar que se sobrescribirá la base '$Database'."
    }
    if (-not (Get-Command $PgRestore -ErrorAction SilentlyContinue)) {
        throw "No se encontró '$PgRestore'. Instala las herramientas de PostgreSQL o usa -PgRestore con la ruta completa."
    }

    $checksumFile = "$BackupFile.sha256"
    if (Test-Path $checksumFile) {
        $esperado = ((Get-Content $checksumFile -Raw) -split '\s+')[0].ToLower()
        $actual = (Get-FileHash -Path $BackupFile -Algorithm SHA256).Hash.ToLower()
        if ($esperado -ne $actual) {
            throw "El checksum del backup no coincide. Archivo posiblemente corrupto."
        }
        Write-Log "Checksum verificado correctamente sha256=$actual"
    } else {
        Write-Log "El backup no tiene archivo .sha256; se omite la verificación de integridad" "WARN"
    }

    Write-Log "Iniciando restauración database=$Database server=$Server archivo=$BackupFile"
    if ($Password) { $env:PGPASSWORD = $Password }

    & $PgRestore "--host=$Server" "--port=$Port" "--username=$User" "--dbname=$Database" `
        "--clean" "--if-exists" "--no-owner" "--no-privileges" "--verbose" $BackupFile
    if ($LASTEXITCODE -ne 0) {
        throw "pg_restore terminó con código $LASTEXITCODE. Revisa la salida anterior."
    }

    Write-Log "Restauración completada correctamente database=$Database"
    exit 0
}
catch {
    Write-Log "Restauración falló: $($_.Exception.Message)" "ERROR"
    exit 1
}
