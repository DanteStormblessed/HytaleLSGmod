<#
.SYNOPSIS
    Suma (o resta) puntos de prueba en todas las dimensiones base de LifeSync-Games.

.DESCRIPTION
    Usa la API local de LSG Client (http://localhost:3333), que reutiliza la sesion
    abierta en la app: no pide contrasena. La cuenta logeada en LSG Client debe tener
    rol admin, researcher o developer (POST /players/{id}/points/adjust).

    Por seguridad solo corre si LSG Client esta en el ambiente "Local Docker";
    para usarlo contra la API remota hay que pasar -AllowRemote.

.EXAMPLE
    .\scripts\add-test-points.ps1
    Suma 500 puntos en Social, Fisico, Afectivo y Mental al jugador logeado.

.EXAMPLE
    .\scripts\add-test-points.ps1 -Amount 200 -AttributeIds 2,4
    Suma 200 puntos solo en Fisico y Mental.

.EXAMPLE
    .\scripts\add-test-points.ps1 -Amount 500 -Direction DEBIT
    Quita 500 puntos de cada dimension (deshace una ejecucion anterior).
#>
param(
    [int]$Amount = 500,
    # Social=1, Fisico=2, Afectivo=3, Mental=4 (las dimensiones del mod).
    # Linguistico=5 existe como atributo pero no tiene point_dimension en la BD local (404).
    [int[]]$AttributeIds = @(1, 2, 3, 4),
    # Jugador destino; por defecto el que tiene la sesion abierta en LSG Client.
    [int]$PlayerId = 0,
    [ValidateSet("CREDIT", "DEBIT")]
    [string]$Direction = "CREDIT",
    [string]$BaseUrl = "http://localhost:3333",
    [switch]$AllowRemote
)

$ErrorActionPreference = "Stop"
$names = @{ 1 = "Social"; 2 = "Fisico"; 3 = "Afectivo"; 4 = "Mental"; 5 = "Linguistico" }

function Get-ApiError($err) {
    try {
        $body = $err.ErrorDetails.Message | ConvertFrom-Json
        if ($body.summary) { return $body.summary }
        if ($body.detail) { return ($body.detail | Out-String).Trim() }
        if ($body.error) { return $body.error }
    } catch {}
    return $err.Exception.Message
}

if ($Amount -le 0) { throw "-Amount debe ser mayor que 0." }

# 1. Ambiente de LSG Client (local = Docker, remote = nube)
$profilePath = Join-Path $env:APPDATA "LSG Client\connection-profile.json"
$target = "desconocido"
if (Test-Path $profilePath) {
    $target = (Get-Content $profilePath -Raw | ConvertFrom-Json).target
}
if ($target -ne "local" -and -not $AllowRemote) {
    Write-Host "LSG Client esta en el ambiente '$target'. Este script solo corre contra Local Docker." -ForegroundColor Red
    Write-Host "Cambia a 'Local Docker' en el login de la app, o usa -AllowRemote si de verdad quieres la nube." -ForegroundColor Yellow
    exit 1
}

# 2. Sesion activa en la app
try {
    $me = Invoke-RestMethod -Uri "$BaseUrl/whoami" -Method Get -TimeoutSec 10
} catch {
    Write-Host "No se pudo leer la sesion de LSG Client ($BaseUrl): $(Get-ApiError $_)" -ForegroundColor Red
    Write-Host "Abre LSG Client e inicia sesion con una cuenta admin, researcher o developer." -ForegroundColor Yellow
    exit 1
}
if ($PlayerId -le 0) { $PlayerId = $me.id_players }
Write-Host "Ambiente: $target | Sesion: $($me.name) [$($me.roles -join ', ')] | Jugador destino: $PlayerId" -ForegroundColor Cyan

# 3. Ajuste por dimension
$failed = 0
foreach ($attr in $AttributeIds) {
    $label = if ($names.ContainsKey($attr)) { $names[$attr] } else { "Atributo $attr" }
    $body = @{
        attribute_id = $attr
        direction    = $Direction
        amount       = $Amount
        reason       = "Puntos de prueba (script add-test-points)"
    } | ConvertTo-Json
    try {
        $r = Invoke-RestMethod -Uri "$BaseUrl/players/$PlayerId/points/adjust" -Method Post `
            -ContentType "application/json" -Body $body -TimeoutSec 15
        $sign = if ($Direction -eq "CREDIT") { "+" } else { "-" }
        Write-Host ("  {0,-12} {1}{2}  ({3})" -f $label, $sign, $Amount, $r.dimension_code) -ForegroundColor Green
    } catch {
        $failed++
        Write-Host ("  {0,-12} ERROR: {1}" -f $label, (Get-ApiError $_)) -ForegroundColor Red
    }
}

# 4. Saldo final
try {
    $points = Invoke-RestMethod -Uri "$BaseUrl/players/$PlayerId/attributes/points" -Method Get -TimeoutSec 10
    Write-Host "`nSaldo actual:" -ForegroundColor Cyan
    foreach ($p in $points) {
        Write-Host ("  {0,-12} {1}" -f $p.attribute_name, $p.balance_ledger)
    }
} catch {
    Write-Host "No se pudo consultar el saldo final: $(Get-ApiError $_)" -ForegroundColor Yellow
}

if ($failed -gt 0) { exit 1 }
