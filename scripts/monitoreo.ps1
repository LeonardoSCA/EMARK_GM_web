<#
.SYNOPSIS
    Verifica la salud y las métricas expuestas por Spring Boot Actuator.

.DESCRIPTION
    Consulta /actuator/health, /actuator/info, /actuator/prometheus y, si se
    proporciona un token de administrador, /actuator/metrics. Devuelve código
    de salida 1 cuando el estado de salud no es UP.

.EXAMPLE
    .\scripts\monitoreo.ps1
    .\scripts\monitoreo.ps1 -BaseUrl "http://localhost:8080" -Token $tokenAdmin
#>
param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Token = ""
)

$ErrorActionPreference = "Stop"
$headers = @{}
if ($Token) { $headers["Authorization"] = "Bearer $Token" }

function Consultar {
    param([string]$Ruta)
    $url = "$($BaseUrl.TrimEnd('/'))$Ruta"
    $inicio = Get-Date
    try {
        $respuesta = Invoke-WebRequest -Uri $url -Headers $headers -UseBasicParsing -TimeoutSec 15
        $contenido = $respuesta.Content
        if ($contenido -is [byte[]]) {
            $contenido = [System.Text.Encoding]::UTF8.GetString($contenido)
        }
        [pscustomobject]@{
            Recurso = $Ruta
            Estado = $respuesta.StatusCode
            DuracionMs = [int]((Get-Date) - $inicio).TotalMilliseconds
            Resultado = "OK"
            Detalle = $contenido
        }
    } catch {
        [pscustomobject]@{
            Recurso = $Ruta
            Estado = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
            DuracionMs = [int]((Get-Date) - $inicio).TotalMilliseconds
            Resultado = "ERROR"
            Detalle = $_.Exception.Message
        }
    }
}

$resultados = @(
    (Consultar "/actuator/health"),
    (Consultar "/actuator/info"),
    (Consultar "/actuator/prometheus")
)
if ($Token) {
    $resultados += Consultar "/actuator/metrics/emark.pedidos.creados"
    $resultados += Consultar "/actuator/metrics/emark.inventario.stock_bajo"
}

$resultados | Format-Table Recurso, Estado, DuracionMs, Resultado -AutoSize
Write-Host ""
Write-Host "Detalle de salud:"
$salud = $resultados | Where-Object { $_.Recurso -eq "/actuator/health" } | Select-Object -First 1
Write-Host $salud.Detalle

if ($salud.Resultado -ne "OK") {
    Write-Error "El sistema no responde en $BaseUrl/actuator/health"
    exit 1
}

$json = $null
try {
    $json = $salud.Detalle | ConvertFrom-Json
} catch {
    Write-Warning "No se pudo interpretar el JSON de salud: $($_.Exception.Message)"
}
if ($null -ne $json -and $json.status -ne "UP") {
    Write-Error "Estado de salud no saludable: $($json.status)"
    exit 1
}

Write-Host "Verificación completada: sistema operativo." -ForegroundColor Green
exit 0
