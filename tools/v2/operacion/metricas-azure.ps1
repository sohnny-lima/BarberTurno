# Métricas clave de producción desde Azure Monitor (métricas de plataforma, sin coste) y evaluación
# de umbrales (diaria, Programador de tareas). Guarda metricas/metricas-AAAAMMDD-HHmm.json, añade una
# fila a metricas/resumen.csv y registra INFO/WARN/ERROR por cada métrica fuera de umbral.
# Requiere la CLI de Azure con sesión (lectura). Código de salida: 0 normal, 2 si alguna métrica
# supera un umbral de ERROR, 1 si no se pudieron obtener las métricas.
# Uso: pwsh -File tools/v2/operacion/metricas-azure.ps1 [-Horas 24] [-Dir D:\Operaciones\BarberIA]
param([string]$Dir, [int]$Horas = 24)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$Dir = Get-DirOperacion $Dir
$env:MSYS_NO_PATHCONV = '1'

# Umbrales (docs/v2/36-monitoreo-mantenimiento.md §4). Plan B1 (1,75 GB) y PostgreSQL B1ms (50 conexiones).
$umbrales = [ordered]@{
    tasa_5xx_pct          = @{ warn = 1;    error = 5 }
    tiempo_medio_s        = @{ warn = 1.5;  error = 3 }
    tiempo_hora_peor_s    = @{ warn = 5;    error = 15 }
    memoria_app_max_mb    = @{ warn = 1200; error = 1500 }
    pg_cpu_hora_peor_pct  = @{ warn = 80;   error = 95 }
    # 90 % daba un aviso casi diario: la caché de PostgreSQL mantiene la memoria alta (observación del 08/12/2026).
    pg_memoria_max_pct    = @{ warn = 95;   error = 98 }
    pg_almacenamiento_pct = @{ warn = 80;   error = 90 }
    pg_conexiones_max     = @{ warn = 40;   error = 47 }
}

function Get-Serie($json, [string]$nombre, [string]$agregado) {
    $m = $json.value | Where-Object { $_.name.value -eq $nombre }
    if (-not $m -or -not $m.timeseries) { return @() }
    return @($m.timeseries[0].data | ForEach-Object { $_.$agregado } | Where-Object { $null -ne $_ })
}
function Get-Metricas([string]$recurso, [string[]]$metricas, [string]$agregados) {
    $fin = [DateTimeOffset]::UtcNow; $ini = $fin.AddHours(-$Horas)
    $salida = az monitor metrics list --resource $recurso --metrics @metricas `
        --start-time $ini.ToString('yyyy-MM-ddTHH:mm:ssZ') --end-time $fin.ToString('yyyy-MM-ddTHH:mm:ssZ') `
        --interval PT1H --aggregation $agregados.Split(' ') -o json 2>$null
    if ($LASTEXITCODE -ne 0) { throw "Azure Monitor no respondió para $recurso." }
    return ($salida | ConvertFrom-Json)
}

try {
    Assert-SesionAzure
    $g = $Config.GrupoRecursos
    # Reconciliación: si un respaldo se cortó de golpe (apagado, límite del Programador) y no hay
    # ninguno en curso, se retira la regla temporal del cortafuegos que pudo quedar abierta.
    $bloqueo = Join-Path $Dir 'respaldos\.respaldo.lock'
    $residual = az postgres flexible-server firewall-rule list -g $g -s $Config.Servidor --query "[?name=='respaldo-programado'].name" -o tsv 2>$null
    if ($LASTEXITCODE -eq 0 -and $residual -and -not (Test-Path $bloqueo)) {
        az postgres flexible-server firewall-rule delete -g $g -s $Config.Servidor -n respaldo-programado --yes -o none 2>$null
        $nivel = if ($LASTEXITCODE -eq 0) { 'WARN' } else { 'ERROR' }
        Write-Registro -Nivel $nivel -Evento 'respaldo.cortafuegos' -Mensaje "Regla temporal «respaldo-programado» residual encontrada sin respaldo en curso; retirada: $($LASTEXITCODE -eq 0)." -Dir $Dir
    }
    $idApp = az webapp show -g $g -n $Config.App --query id -o tsv
    $idPg = az postgres flexible-server show -g $g -n $Config.Servidor --query id -o tsv
    $app = Get-Metricas $idApp @('Requests', 'Http5xx', 'Http4xx', 'HttpResponseTime', 'MemoryWorkingSet', 'CpuTime') 'Total Average Maximum'
    $pg = Get-Metricas $idPg @('cpu_percent', 'memory_percent', 'storage_percent', 'active_connections') 'Average Maximum'
} catch {
    Write-Registro -Nivel ERROR -Evento 'metricas.fallo' -Mensaje $_.Exception.Message -Dir $Dir
    exit 1
}

$peticiones = (Get-Serie $app 'Requests' 'total' | Measure-Object -Sum).Sum
$e5xx = (Get-Serie $app 'Http5xx' 'total' | Measure-Object -Sum).Sum
$e4xx = (Get-Serie $app 'Http4xx' 'total' | Measure-Object -Sum).Sum
# Tiempo medio ponderado por las peticiones de cada hora, emparejando las series por marca de tiempo.
function Get-Puntos($json, [string]$nombre) {
    $m = @($json.value | Where-Object { $_.name.value -eq $nombre })
    if (-not $m -or -not $m[0].timeseries) { return @() }
    return @($m[0].timeseries[0].data)
}
$porHora = @{}; foreach ($p in (Get-Puntos $app 'HttpResponseTime')) { $porHora[[string]$p.timeStamp] = $p.average }
$suma = 0.0; $n = 0.0; $peorHora = 0.0
foreach ($p in (Get-Puntos $app 'Requests')) {
    $c = [double]($p.total ?? 0); $a = $porHora[[string]$p.timeStamp]
    if ($c -gt 0 -and $null -ne $a) { $suma += $a * $c; $n += $c; if ($a -gt $peorHora) { $peorHora = $a } }
}
$resultado = [ordered]@{
    periodo_horas         = $Horas
    generado_utc          = [DateTimeOffset]::UtcNow.ToString('o')
    peticiones            = [int]$peticiones
    errores_5xx           = [int]$e5xx
    errores_4xx           = [int]$e4xx
    tasa_5xx_pct          = if ($peticiones -gt 0) { [math]::Round(100 * $e5xx / $peticiones, 2) } else { 0 }
    tiempo_medio_s        = if ($n -gt 0) { [math]::Round($suma / $n, 3) } else { 0 }
    tiempo_hora_peor_s    = [math]::Round($peorHora, 3)
    cpu_app_segundos      = [math]::Round(((Get-Serie $app 'CpuTime' 'total') | Measure-Object -Sum).Sum, 1)
    memoria_app_max_mb    = [math]::Round((((Get-Serie $app 'MemoryWorkingSet' 'maximum') | Measure-Object -Maximum).Maximum ?? 0) / 1MB, 0)
    pg_cpu_media_pct      = [math]::Round((((Get-Serie $pg 'cpu_percent' 'average') | Measure-Object -Average).Average ?? 0), 2)
    pg_cpu_hora_peor_pct  = [math]::Round((((Get-Serie $pg 'cpu_percent' 'average') | Measure-Object -Maximum).Maximum ?? 0), 2)
    pg_memoria_max_pct    = [math]::Round((((Get-Serie $pg 'memory_percent' 'maximum') | Measure-Object -Maximum).Maximum ?? 0), 2)
    pg_almacenamiento_pct = [math]::Round((((Get-Serie $pg 'storage_percent' 'maximum') | Measure-Object -Maximum).Maximum ?? 0), 2)
    pg_conexiones_max     = [int]((((Get-Serie $pg 'active_connections' 'maximum') | Measure-Object -Maximum).Maximum) ?? 0)
}

$peor = 'INFO'
foreach ($k in $umbrales.Keys) {
    $v = [double]$resultado[$k]; $u = $umbrales[$k]
    $nivel = if ($v -ge $u.error) { 'ERROR' } elseif ($v -ge $u.warn) { 'WARN' } else { $null }
    if ($nivel) {
        if ($nivel -eq 'ERROR' -or $peor -eq 'INFO') { $peor = $nivel }
        Write-Registro -Nivel $nivel -Evento 'metricas.umbral' -Mensaje "$k = $v (aviso $($u.warn), crítico $($u.error)) en las últimas $Horas h." -Datos @{ metrica = $k; valor = $v } -Dir $Dir
    }
}
$resultado['evaluacion'] = $peor
$sello = Get-Date -Format 'yyyyMMdd-HHmm'
$resultado | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $Dir "metricas\metricas-$sello.json") -Encoding utf8
$csv = Join-Path $Dir 'metricas\resumen.csv'
if (-not (Test-Path $csv)) { (@('fecha_lima') + @($resultado.Keys | Where-Object { $_ -ne 'generado_utc' })) -join ',' | Set-Content $csv -Encoding utf8 }
(@(Get-HoraLima) + @($resultado.Keys | Where-Object { $_ -ne 'generado_utc' } | ForEach-Object { $resultado[$_] })) -join ',' | Add-Content $csv -Encoding utf8
Write-Registro -Nivel INFO -Evento 'metricas.ok' -Mensaje ("{0} peticiones, 5xx {1} %, tiempo medio {2} s, PG CPU media {3} %; evaluación {4}." -f $resultado.peticiones, $resultado.tasa_5xx_pct, $resultado.tiempo_medio_s, $resultado.pg_cpu_media_pct, $peor) -Dir $Dir
Remove-Antiguos -Carpeta (Join-Path $Dir 'metricas') -Patron 'metricas-*.json' -Dias 180 -Dir $Dir
Remove-Antiguos -Carpeta (Join-Path $Dir 'registros') -Patron 'operacion-*.jsonl' -Dias 365 -Dir $Dir
Remove-Antiguos -Carpeta (Join-Path $Dir 'salud') -Patron 'salud-*.csv' -Dias 365 -Dir $Dir
$resultado
if ($peor -eq 'ERROR') { exit 2 }
exit 0
