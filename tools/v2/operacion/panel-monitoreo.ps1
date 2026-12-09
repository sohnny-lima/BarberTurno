# Panel de monitoreo local de BarberIA: genera D:\Operaciones\BarberIA\panel.html con la salud actual,
# las métricas diarias de Azure Monitor de los últimos N días (gráficos SVG sin dependencias externas),
# el historial de comprobaciones, el estado de las tareas programadas, los últimos respaldos y los
# últimos avisos del registro de operación. Solo lectura. Uso:
#   pwsh -File tools/v2/operacion/panel-monitoreo.ps1 [-Dias 30] [-Abrir] [-Dir D:\Operaciones\BarberIA]
param([string]$Dir, [int]$Dias = 30, [switch]$Abrir)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$Dir = Get-DirOperacion $Dir
$env:MSYS_NO_PATHCONV = '1'
function Esc([object]$t) { return [Net.WebUtility]::HtmlEncode([string]$t) }

# --- Datos de Azure Monitor (diarios)
Assert-SesionAzure
$g = $Config.GrupoRecursos
$idApp = az webapp show -g $g -n $Config.App --query id -o tsv
$idPg = az postgres flexible-server show -g $g -n $Config.Servidor --query id -o tsv
$fin = [DateTimeOffset]::UtcNow; $ini = $fin.AddDays(-$Dias)
$rango = @('--start-time', $ini.ToString('yyyy-MM-ddTHH:mm:ssZ'), '--end-time', $fin.ToString('yyyy-MM-ddTHH:mm:ssZ'), '--interval', 'P1D')
$app = az monitor metrics list --resource $idApp --metrics Requests Http5xx HttpResponseTime MemoryWorkingSet @rango --aggregation Total Average Maximum -o json
if ($LASTEXITCODE -ne 0) { throw 'Azure Monitor no respondió (aplicación).' }
$app = $app | ConvertFrom-Json
$pg = az monitor metrics list --resource $idPg --metrics cpu_percent memory_percent storage_percent active_connections @rango --aggregation Average Maximum -o json
if ($LASTEXITCODE -ne 0) { throw 'Azure Monitor no respondió (PostgreSQL).' }
$pg = $pg | ConvertFrom-Json
function Serie($json, $nombre, $agr) {
    $m = @($json.value | Where-Object { $_.name.value -eq $nombre })
    if (-not $m -or -not $m[0].timeseries) { return @() }
    return @($m[0].timeseries[0].data | ForEach-Object { [pscustomobject]@{ dia = ([DateTimeOffset]$_.timeStamp).ToString('dd/MM'); v = [double]($_.$agr ?? 0) } })
}
function Grafico([string]$titulo, $serie, [string]$unidad, [double]$umbral = -1, [string]$color = '#15803d') {
    $serie = @($serie)
    $w = 560; $h = 170; $max = [math]::Max(1e-9, ((@($serie | ForEach-Object v) + @($umbral)) | Measure-Object -Maximum).Maximum)
    $bw = $w / [math]::Max(1, $serie.Count)
    $barras = for ($i = 0; $i -lt $serie.Count; $i++) {
        $bh = [math]::Round(($serie[$i].v / $max) * ($h - 30), 1); $x = [math]::Round($i * $bw + 1, 1)
        "<rect x='$x' y='$($h - 18 - $bh)' width='$([math]::Round($bw - 2, 1))' height='$bh' fill='$color'><title>$($serie[$i].dia): $([math]::Round($serie[$i].v, 2)) $unidad</title></rect>"
        if ($i % 5 -eq 0) { "<text x='$x' y='$($h - 4)' font-size='10' fill='#555'>$($serie[$i].dia)</text>" }
    }
    $linea = if ($umbral -ge 0) { $y = [math]::Round($h - 18 - ($umbral / $max) * ($h - 30), 1); "<line x1='0' x2='$w' y1='$y' y2='$y' stroke='#b91c1c' stroke-dasharray='5 4'/><text x='$($w - 120)' y='$($y - 3)' font-size='10' fill='#b91c1c'>umbral $umbral $unidad</text>" }
    $ultimo = if ($serie.Count) { [math]::Round($serie[-1].v, 2) } else { '—' }
    $maxTxt = if ($serie.Count) { [math]::Round((@($serie | ForEach-Object v) | Measure-Object -Maximum).Maximum, 2) } else { '—' }
    return "<div class='card'><h3>$(Esc $titulo)</h3><p class='dato'>hoy: <b>$ultimo $unidad</b> · máx. $Dias d: $maxTxt $unidad</p><svg viewBox='0 0 $w $h' width='100%'>$($barras -join '')$linea</svg></div>"
}

# --- Datos locales
$salud = @(); $csv = Get-ChildItem (Join-Path $Dir 'salud') -Filter 'salud-*.csv' | Sort-Object Name | Select-Object -Last 2
foreach ($f in $csv) { $salud += Import-Csv $f.FullName }
$ultimaSalud = $salud | Select-Object -Last 1
$okSalud = @($salud | Where-Object estado -eq 'UP').Count
$tareas = Get-ScheduledTask -TaskPath '\BarberIA\' -ErrorAction SilentlyContinue | ForEach-Object { $i = $_ | Get-ScheduledTaskInfo; [pscustomobject]@{ n = $_.TaskName; u = $i.LastRunTime; r = $i.LastTaskResult; p = $i.NextRunTime } }
$respaldos = Get-ChildItem (Join-Path $Dir 'respaldos') -Directory | Where-Object Name -match '^\d{8}-\d{6}' | Sort-Object Name -Descending | Select-Object -First 5
$eventos = @(Get-ChildItem (Join-Path $Dir 'registros') -Filter 'operacion-*.jsonl' | Sort-Object Name | Select-Object -Last 1 | Get-Content | ConvertFrom-Json) | Select-Object -Last 12
$salud_html = if ($ultimaSalud) { "<span class='$(if ($ultimaSalud.estado -eq 'UP') {'ok'} else {'mal'})'>$(Esc $ultimaSalud.estado)</span> · HTTP $(Esc $ultimaSalud.http) · $(Esc $ultimaSalud.ms) ms · $(Esc $ultimaSalud.fecha_lima)" } else { 'sin datos' }

$html = @"
<!DOCTYPE html><html lang='es'><head><meta charset='utf-8'><title>BarberIA · Panel de monitoreo</title>
<style>body{font-family:Segoe UI,Arial,sans-serif;margin:0;background:#f4f6f4;color:#1c1f1c}header{background:#14532d;color:#fff;padding:14px 24px}header h1{margin:0;font-size:22px}header p{margin:4px 0 0;opacity:.85;font-size:13px}
main{display:grid;grid-template-columns:repeat(3,1fr);gap:14px;padding:16px 24px}.card{background:#fff;border-radius:10px;padding:12px 16px;box-shadow:0 1px 3px #0002}.card h3{margin:0 0 4px;font-size:15px;color:#14532d}.dato{margin:0 0 6px;font-size:12px;color:#444}
.ancho{grid-column:span 3}.dos{grid-column:span 2}table{border-collapse:collapse;width:100%;font-size:12px}td,th{border-bottom:1px solid #e5e7eb;padding:4px 6px;text-align:left}.ok{color:#15803d;font-weight:700}.mal{color:#b91c1c;font-weight:700}.WARN{color:#b45309;font-weight:600}.ERROR{color:#b91c1c;font-weight:700}.grande{font-size:20px}</style></head><body>
<header><h1>BarberIA · Panel de monitoreo de producción</h1><p>App Service $($Config.App) · PostgreSQL $($Config.Servidor) · generado $(Get-HoraLima) (Lima) · Azure Monitor, últimos $Dias días · tools/v2/operacion/panel-monitoreo.ps1</p></header><main>
<div class='card'><h3>Salud actual (/actuator/health)</h3><p class='grande'>$salud_html</p><p class='dato'>$okSalud de $($salud.Count) comprobaciones UP en los dos últimos registros mensuales (cada 15 min)</p></div>
<div class='card dos'><h3>Tareas programadas (\BarberIA\)</h3><table><tr><th>Tarea</th><th>Última ejecución</th><th>Resultado</th><th>Próxima</th></tr>$(($tareas | ForEach-Object { "<tr><td>$($_.n)</td><td>$($_.u)</td><td class='$(if ($_.r -eq 0) {'ok'} else {'mal'})'>$($_.r)</td><td>$($_.p)</td></tr>" }) -join '')</table></div>
$(Grafico 'Peticiones por día' (Serie $app 'Requests' 'total') 'pet.')
$(Grafico 'Errores 5xx por día' (Serie $app 'Http5xx' 'total') 'err.' -1 '#b91c1c')
$(Grafico 'Tiempo medio de respuesta (diario)' (Serie $app 'HttpResponseTime' 'average') 's' 1.5 '#0369a1')
$(Grafico 'Memoria de la aplicación (máx. diario)' (Serie $app 'MemoryWorkingSet' 'maximum' | ForEach-Object { [pscustomobject]@{ dia = $_.dia; v = $_.v / 1MB } }) 'MB' 1200 '#7c3aed')
$(Grafico 'PostgreSQL · CPU media diaria' (Serie $pg 'cpu_percent' 'average') '%' 80 '#c2410c')
$(Grafico 'PostgreSQL · conexiones activas (máx.)' (Serie $pg 'active_connections' 'maximum') 'con.' 40 '#0f766e')
<div class='card'><h3>Últimos respaldos lógicos</h3><table><tr><th>Carpeta</th><th>Verificación</th></tr>$(($respaldos | ForEach-Object { $v = Join-Path $_.FullName 'verificacion.txt'; "<tr><td>$($_.Name)</td><td>$(if (Test-Path $v) { Esc ((Get-Content $v) -replace '^verificado ','') } elseif ($_.Name -like '*FALLIDO') {'<span class=mal>fallido</span>'} else {'—'})</td></tr>" }) -join '')</table></div>
<div class='card dos'><h3>Últimos eventos del registro de operación (JSON, niveles)</h3><table><tr><th>UTC</th><th>Nivel</th><th>Evento</th><th>Mensaje</th></tr>$(($eventos | ForEach-Object { "<tr><td>$($_.'@timestamp')</td><td class='$($_.'log.level')'>$($_.'log.level')</td><td>$(Esc $_.'event.action')</td><td>$(Esc $_.message)</td></tr>" }) -join '')</table></div>
</main></body></html>
"@
$salida = Join-Path $Dir 'panel.html'
$html | Set-Content $salida -Encoding utf8
Write-Registro -Nivel INFO -Evento 'panel.generado' -Mensaje "Panel de monitoreo generado ($Dias días)." -Dir $Dir
if ($Abrir) { Start-Process $salida }
$salida
