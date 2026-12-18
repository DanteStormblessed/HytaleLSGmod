<#
.SYNOPSIS
    Registra las recompensas del LifeSync-Games Mod como mecanicas del videojuego "Hytale"
    en la base de datos de LifeSync-Games (sin necesidad de abrir Hytale).

.DESCRIPTION
    Hace lo mismo que el comando /lsg sync del mod:
      1. Inicia sesion (cuenta con rol admin, researcher o developer).
      2. Busca el videojuego "Hytale" (lo crea con HytaleClient.exe si no existe).
      3. POST /videogames/{id}/mechanics/bulk con docs/admin/hytale-mechanics.json.
      4. Verifica que cada mecanica quedo con options.reward_id, attribute_id y cost_amount.

    Es idempotente: las mecanicas que ya existen se informan como "ya existia" y NO se modifican.
    Si una existente tiene opciones distintas a las del archivo, el script lo advierte.

    Dos formas de autenticarse:
      - Por defecto: pide usuario y contrasena y hace login contra -BaseUrl (produccion).
      - -UseLsgClient: usa la sesion abierta en la app LSG Client (http://localhost:3333),
        sin pedir contrasena. El ambiente es el que tenga la app (Remote API o Local Docker).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\register-mechanics.ps1 -DryRun
    Solo consulta: muestra que se crearia, sin escribir nada.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\register-mechanics.ps1
    Registra en produccion (https://core.lifesyncgames.info) pidiendo usuario y contrasena.

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\scripts\register-mechanics.ps1 -UseLsgClient
    Registra en el ambiente de LSG Client usando su sesion.
#>
param(
    [string]$BaseUrl = "https://core.lifesyncgames.info",
    [switch]$UseLsgClient,
    [string]$AppUrl = "http://localhost:3333",
    [string]$GameName = "Hytale",
    [string]$Executable = "HytaleClient.exe",
    [string]$MechanicsFile = (Join-Path $PSScriptRoot "..\docs\admin\hytale-mechanics.json"),
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

function Get-ApiError($err) {
    try {
        $body = $err.ErrorDetails.Message | ConvertFrom-Json
        if ($body.summary) { return $body.summary }
        if ($body.detail) { return ($body.detail | ConvertTo-Json -Compress -Depth 5) }
        if ($body.error) { return $body.error }
    } catch {}
    return $err.Exception.Message
}

function Invoke-Api([string]$Method, [string]$Url, $JsonBody = $null) {
    $params = @{ Method = $Method; Uri = $Url; Headers = $script:headers; TimeoutSec = 30 }
    if ($null -ne $JsonBody) {
        $params.ContentType = "application/json; charset=utf-8"
        $params.Body = [Text.Encoding]::UTF8.GetBytes($JsonBody)
    }
    # En PowerShell 5.1 Invoke-RestMethod entrega un array JSON como UN solo objeto;
    # asignarlo y devolverlo lo enumera, asi @(Invoke-Api ...) no queda con arrays anidados.
    try { $res = Invoke-RestMethod @params; return $res }
    catch {
        $code = $null
        if ($_.Exception.Response) { $code = [int]$_.Exception.Response.StatusCode }
        $msg = Get-ApiError $_
        if ($null -eq $code -and $Url.StartsWith($AppUrl)) { throw "No se pudo conectar con LSG Client en $AppUrl. Abre la app e inicia sesion." }
        if ($code -eq 401) { throw "HTTP 401 en $Method $Url : sesion invalida o expirada. $msg" }
        if ($code -eq 403) { throw "HTTP 403 en $Method $Url : la cuenta necesita rol admin, researcher o developer. $msg" }
        throw "Error en $Method $Url (HTTP $code): $msg"
    }
}

# --- 0. Archivo de mecanicas ---------------------------------------------------
if (-not (Test-Path $MechanicsFile)) { throw "No existe $MechanicsFile (generarlo con: ./gradlew exportMechanics)" }
$mechanicsJson = Get-Content $MechanicsFile -Raw -Encoding UTF8
$wanted = ($mechanicsJson | ConvertFrom-Json).mechanics
Write-Host "Mecanicas en el archivo: $($wanted.Count)" -ForegroundColor Cyan

# --- 1. Sesion ---------------------------------------------------------------
$script:headers = @{ Accept = "application/json" }
if ($UseLsgClient) {
    $coreUrl = $AppUrl.TrimEnd("/")
    $profilePath = Join-Path $env:APPDATA "LSG Client\connection-profile.json"
    $target = "desconocido"
    if (Test-Path $profilePath) { $target = (Get-Content $profilePath -Raw | ConvertFrom-Json).target }
    $me = Invoke-Api GET "$coreUrl/whoami"
    Write-Host "LSG Client ($target) - sesion: $($me.name) (id $($me.id_players), roles: $($me.roles -join ', '))" -ForegroundColor Cyan
} else {
    $base = $BaseUrl.TrimEnd("/")
    $coreUrl = "$base/lsg-core-api"
    $user = Read-Host "Usuario LifeSync-Games ($base)"
    $secure = Read-Host "Contrasena" -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
    try {
        $login = Invoke-RestMethod -Method POST -Uri "$base/lsg-auth/login" -TimeoutSec 30 `
            -ContentType "application/x-www-form-urlencoded" `
            -Body @{ grant_type = "password"; username = $user; password = $plain }
    } catch { throw "Login rechazado: $(Get-ApiError $_)" }
    finally { $plain = $null }
    $script:headers.Authorization = "Bearer $($login.access_token)"
    Write-Host "Sesion iniciada en $base como $user" -ForegroundColor Cyan
}

# --- 2. Videojuego -------------------------------------------------------------
$games = @(Invoke-Api GET "$coreUrl/videogames?refresh=true")
$game = $games | Where-Object { $_.name -and $_.name.ToLower() -eq $GameName.ToLower() } | Select-Object -First 1
if (-not $game) {
    if ($DryRun) {
        Write-Host "[DryRun] El videojuego '$GameName' no existe: se crearia con $Executable y se registrarian las $($wanted.Count) mecanicas." -ForegroundColor Yellow
        return
    }
    $newGame = @{
        name = $GameName; genre = "Sandbox / RPG"; engine = "Hytale Server Plugin (Java)"
        description = "Mod LifeSync-Games para Hytale: canjea recompensas con tus puntos de LSG."
        developer = "LifeSync-Games"; publisher = "none"; executable = $Executable
    } | ConvertTo-Json
    $created = Invoke-Api POST "$coreUrl/videogames" $newGame
    $gameId = [int]$created.id_videogame
    Write-Host "Videojuego '$GameName' creado (ID $gameId)." -ForegroundColor Green
} else {
    $gameId = [int]$game.id_videogame
    Write-Host "Videojuego '$GameName' encontrado (ID $gameId, executable: $($game.executable))." -ForegroundColor Cyan
    if ($game.executable -and $game.executable -ne $Executable) {
        Write-Host "  Aviso: el executable no es $Executable; el overlay F3 de LSG Client podria no detectar Hytale." -ForegroundColor Yellow
    }
}

# --- 3. Registro -----------------------------------------------------------------
$existing = @(Invoke-Api GET "$coreUrl/videogames/$gameId/mechanics")
if ($DryRun) {
    foreach ($m in $wanted) {
        $link = $existing | Where-Object { $_.modifiable_mechanic_name -eq $m.name } | Select-Object -First 1
        if ($link) { Write-Host "  = $($m.name) (ya registrada, mmv $($link.id_modifiable_mechanic_videogame))" }
        else { Write-Host "  + $($m.name) (se crearia: reward_id $($m.options.reward_id), $($m.options.cost_amount) pts, attribute $($m.options.attribute_id))" -ForegroundColor Green }
    }
} else {
    $result = Invoke-Api POST "$coreUrl/videogames/$gameId/mechanics/bulk" $mechanicsJson
    foreach ($r in $result.results) {
        switch ($r.status) {
            "created"  { Write-Host "  + $($r.name) (creada, mmv $($r.id_modifiable_mechanic_videogame))" -ForegroundColor Green }
            "existing" { Write-Host "  = $($r.name) (ya existia, mmv $($r.id_modifiable_mechanic_videogame))" }
            default    { Write-Host "  ! $($r.name): $($r.detail)" -ForegroundColor Red }
        }
    }
    Write-Host "Total: $($result.total) | sincronizadas: $($result.synced) | errores: $($result.errors)"
    $existing = @(Invoke-Api GET "$coreUrl/videogames/$gameId/mechanics")
}

# --- 4. Verificacion ---------------------------------------------------------------
$problems = 0
$wantedIds = @($wanted | ForEach-Object { [int]$_.options.reward_id })
foreach ($m in $wanted) {
    $link = $existing | Where-Object { $_.modifiable_mechanic_name -eq $m.name } | Select-Object -First 1
    if (-not $link) { if (-not $DryRun) { Write-Host "  FALTA: $($m.name)" -ForegroundColor Red; $problems++ }; continue }
    $o = $link.options
    if (-not $o -or $null -eq $o.reward_id -or $null -eq $o.attribute_id -or $null -eq $o.cost_amount) {
        Write-Host "  SIN OPCIONES: $($m.name) (mmv $($link.id_modifiable_mechanic_videogame)) -> en LSG Client saldra 'Unavailable'" -ForegroundColor Red
        $problems++
    } elseif ([int]$o.reward_id -ne [int]$m.options.reward_id -or [int]$o.attribute_id -ne [int]$m.options.attribute_id -or [int]$o.cost_amount -ne [int]$m.options.cost_amount) {
        Write-Host "  DISTINTA: $($m.name) (mmv $($link.id_modifiable_mechanic_videogame)) BD: reward $($o.reward_id)/attr $($o.attribute_id)/costo $($o.cost_amount) - mod: reward $($m.options.reward_id)/attr $($m.options.attribute_id)/costo $($m.options.cost_amount)" -ForegroundColor Yellow
        $problems++
    }
}
foreach ($link in $existing) {
    $rid = $null
    if ($link.options -and $null -ne $link.options.reward_id) { $rid = [int]$link.options.reward_id }
    if ($null -eq $rid -or $wantedIds -notcontains $rid) {
        Write-Host "  SOBRANTE: '$($link.modifiable_mechanic_name)' (mmv $($link.id_modifiable_mechanic_videogame)) no existe en el mod: al canjearla el jugador pierde los puntos. Borrar con DELETE /admin/modifiable-mechanics-videogames/$($link.id_modifiable_mechanic_videogame)" -ForegroundColor Red
        $problems++
    }
}

if ($DryRun) { Write-Host "[DryRun] No se escribio nada." -ForegroundColor Yellow }
if ($problems -eq 0 -and -not $DryRun) { Write-Host "OK: las $($wanted.Count) mecanicas del juego $gameId estan listas." -ForegroundColor Green }
elseif ($problems -gt 0) { Write-Host "$problems problema(s) para revisar (ver arriba)." -ForegroundColor Yellow }
