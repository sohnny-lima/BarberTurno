# Vigilancia de salud y tiempo de respuesta de producción (cada 15 min, Programador de tareas).
# Consulta GET /actuator/health, mide la latencia y guarda una fila por ejecución en
# salud/salud-AAAA-MM.csv. Niveles: INFO (UP y rápido), WARN (lento o un fallo aislado),
# ERROR (caída confirmada: dos ejecuciones seguidas sin UP). Código de salida 1 si no está UP.
# Uso: pwsh -File tools/v2/operacion/vigilar-salud.ps1 [-Dir D:\Operaciones\BarberIA] [-UmbralMs 3000]
param([string]$Dir, [int]$UmbralMs = 3000, [int]$Intentos = 3, [int]$TimeoutSeg = 20)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$Dir = Get-DirOperacion $Dir
$url = "$($Config.Url)/actuator/health"

$http = 0; $estado = 'SIN_RESPUESTA'; $ms = 0; $intento = 0
for ($intento = 1; $intento -le $Intentos; $intento++) {
    $reloj = [Diagnostics.Stopwatch]::StartNew()
    try {
        $r = Invoke-WebRequest -Uri $url -TimeoutSec $TimeoutSeg -SkipHttpErrorCheck -UseBasicParsing
        $reloj.Stop(); $ms = [int]$reloj.Elapsed.TotalMilliseconds; $http = [int]$r.StatusCode
        # Actuator responde application/vnd.spring-boot.actuator.v3+json: PowerShell lo entrega como bytes.
        $cuerpo = if ($r.Content -is [byte[]]) { [Text.Encoding]::UTF8.GetString($r.Content) } else { [string]$r.Content }
        try { $estado = ($cuerpo | ConvertFrom-Json).status } catch { $estado = 'CUERPO_INVALIDO' }
    } catch {
        $reloj.Stop(); $ms = [int]$reloj.Elapsed.TotalMilliseconds; $http = 0; $estado = 'SIN_RESPUESTA'
    }
    if ($http -eq 200 -and $estado -eq 'UP') { break }
    if ($intento -lt $Intentos) { Start-Sleep -Seconds 10 }
}
if ($intento -gt $Intentos) { $intento = $Intentos }

$csv = Join-Path $Dir ("salud\salud-{0}.csv" -f (Get-Date -Format 'yyyy-MM'))
if (-not (Test-Path $csv)) { 'fecha_utc,fecha_lima,http,estado,ms,intentos' | Set-Content -Path $csv -Encoding utf8 }
"{0},{1},{2},{3},{4},{5}" -f [DateTimeOffset]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ssZ'), (Get-HoraLima), $http, $estado, $ms, $intento |
    Add-Content -Path $csv -Encoding utf8

# Estado entre ejecuciones para confirmar caídas y medir su duración.
$archivoEstado = Join-Path $Dir 'salud\estado.json'
# «desde» se guarda en segundos Unix: ConvertFrom-Json convertiría una fecha ISO en [DateTime] dependiente de la cultura.
$previo = [pscustomobject]@{ fallos = 0; desde = $null }
if (Test-Path $archivoEstado) { try { $previo = Get-Content $archivoEstado -Raw | ConvertFrom-Json; [void][int]$previo.fallos; [void][long]$previo.desde; if ($null -eq $previo.fallos) { throw 'estado incompleto' } } catch { $previo = [pscustomobject]@{ fallos = 0; desde = $null } } }
$datos = @{ http = $http; estado = $estado; ms = $ms; intentos = $intento }

if ($http -eq 200 -and $estado -eq 'UP') {
    if ($previo.fallos -ge 2 -and $previo.desde) {
        $min = [int](([DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - [long]$previo.desde) / 60)
        Write-Registro -Nivel INFO -Evento 'salud.recuperada' -Mensaje "Producción recuperada tras unos $min min sin servicio." -Datos ($datos + @{ minutos_caida = $min }) -Dir $Dir
    }
    if ($ms -gt $UmbralMs) {
        Write-Registro -Nivel WARN -Evento 'salud.lenta' -Mensaje "Salud UP pero lenta: $ms ms (umbral $UmbralMs ms)." -Datos $datos -Dir $Dir
    } else {
        Write-Registro -Nivel INFO -Evento 'salud.ok' -Mensaje "Salud UP en $ms ms." -Datos $datos -Dir $Dir
    }
    [pscustomobject]@{ fallos = 0; desde = $null } | ConvertTo-Json | Set-Content $archivoEstado -Encoding utf8
    exit 0
}

$fallos = [int]$previo.fallos + 1
$desde = if ($previo.desde) { [long]$previo.desde } else { [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() }
[pscustomobject]@{ fallos = $fallos; desde = $desde } | ConvertTo-Json | Set-Content $archivoEstado -Encoding utf8
if ($fallos -ge 2) {
    Write-Registro -Nivel ERROR -Evento 'salud.caida' -Mensaje "Caída confirmada ($fallos comprobaciones seguidas sin UP): HTTP $http, estado $estado." -Datos ($datos + @{ fallos = $fallos }) -Dir $Dir
} else {
    Write-Registro -Nivel WARN -Evento 'salud.fallo' -Mensaje "Comprobación sin UP (se confirmará en la siguiente): HTTP $http, estado $estado." -Datos $datos -Dir $Dir
}
exit 1
