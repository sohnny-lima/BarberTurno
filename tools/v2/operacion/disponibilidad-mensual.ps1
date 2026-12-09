# Concilia RNF-02 por mes civil de Lima con Azure Monitor y ventanas documentadas (V2-DA-176).
# Solo lectura en Azure. Salidas 0/1/2 = INFO (>=99 %), WARN (>=98 %) o ERROR (<98 %).
# Uso: pwsh -File tools/v2/operacion/disponibilidad-mensual.ps1 [-Mes yyyy-MM] [-Dir ruta] [-Simular]
param(
    [ValidatePattern('^\d{4}-\d{2}$')][string]$Mes = [DateTimeOffset]::UtcNow.ToOffset([TimeSpan]::FromHours(-5)).AddMonths(-1).ToString('yyyy-MM'),
    [string]$Dir,
    [switch]$Simular
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')

# ConvertFrom-Json puede entregar fechas como texto o DateTime según la versión de PowerShell.
function ConvertTo-Instante($Valor) {
    if ($Valor -is [DateTimeOffset]) { return $Valor }
    if ($Valor -is [DateTime]) {
        if ($Valor.Kind -eq [DateTimeKind]::Unspecified) { throw 'Se requiere una fecha ISO-8601 con desfase.' }
        return [DateTimeOffset]$Valor
    }
    if ([string]$Valor -notmatch '(Z|[+-]\d{2}:\d{2})$') { throw 'Se requiere una fecha ISO-8601 con desfase.' }
    return [DateTimeOffset]::Parse([string]$Valor, [Globalization.CultureInfo]::InvariantCulture)
}

# Recorta al mes y une ventanas contiguas o solapadas: nunca se descuentan minutos dos veces.
function Merge-Ventanas([array]$Ventanas, [DateTimeOffset]$Inicio, [DateTimeOffset]$Fin) {
    $unidas = [Collections.Generic.List[object]]::new()
    foreach ($v in @($Ventanas | Sort-Object inicio)) {
        $desde = if ($v.inicio -lt $Inicio) { $Inicio } else { $v.inicio }
        $hasta = if ($v.fin -gt $Fin) { $Fin } else { $v.fin }
        if ($hasta -le $desde) { continue }
        if ($unidas.Count -and $desde -le $unidas[-1].fin) {
            if ($hasta -gt $unidas[-1].fin) { $unidas[-1].fin = $hasta }
        } else { $unidas.Add(@{ inicio = $desde; fin = $hasta }) }
    }
    return $unidas.ToArray()
}

function Get-Solapamiento([DateTimeOffset]$Inicio, [DateTimeOffset]$Fin, [array]$Ventanas) {
    $minutos = 0.0
    foreach ($v in $Ventanas) {
        $desde = if ($v.inicio -gt $Inicio) { $v.inicio } else { $Inicio }
        $hasta = if ($v.fin -lt $Fin) { $v.fin } else { $Fin }
        if ($hasta -gt $desde) { $minutos += ($hasta - $desde).TotalMinutes }
    }
    return $minutos
}

function Get-Evaluacion([double]$Porcentaje) {
    if ($Porcentaje -lt 98) { return @{ nivel = 'ERROR'; codigo = 2 } }
    if ($Porcentaje -lt 99) { return @{ nivel = 'WARN'; codigo = 1 } }
    return @{ nivel = 'INFO'; codigo = 0 }
}

# Núcleo sin red ni escritura, compartido por la consulta real y la simulación.
function Get-Conciliacion([DateTimeOffset]$Inicio, [DateTimeOffset]$Fin, [array]$Puntos, [array]$Ventanas) {
    $mantenimiento = @(); $registradas = @(); $detalleVentanas = @()
    foreach ($v in $Ventanas) {
        foreach ($campo in 'inicio', 'fin', 'motivo', 'fuente') {
            if (-not $v[$campo]) { throw "Ventana sin $campo." }
        }
        $desde = ConvertTo-Instante $v.inicio; $hasta = ConvertTo-Instante $v.fin
        if ($hasta -le $desde) { throw 'Ventana con fin anterior o igual al inicio.' }
        $tipo = if ($v['tipo']) { $v.tipo } else { 'mantenimiento' }
        if ($tipo -notin 'mantenimiento', 'caida-registrada') { throw "Tipo de ventana desconocido: $tipo." }
        if ($hasta -le $Inicio -or $desde -ge $Fin) { continue }
        $detalleVentanas += $v
        $rango = @{ inicio = $desde; fin = $hasta }
        if ($tipo -eq 'mantenimiento') { $mantenimiento += $rango } else { $registradas += $rango }
    }
    $mantenimiento = @(Merge-Ventanas $mantenimiento $Inicio $Fin)
    $registradas = @(Merge-Ventanas $registradas $Inicio $Fin)
    $intersecciones = @()
    foreach ($r in $registradas) {
        $intersecciones += @(Merge-Ventanas $mantenimiento $r.inicio $r.fin)
    }
    $porInstante = @{}
    foreach ($p in $Puntos) {
        $instante = ConvertTo-Instante $p.timeStamp
        # Azure puede incluir el extremo final: el mes es [inicio, fin).
        if ($instante -lt $Inicio -or $instante -ge $Fin) { continue }
        if (($instante - $Inicio).TotalSeconds % 300 -ne 0) { throw 'Métrica fuera de la cuadrícula PT5M.' }
        $clave = $instante.ToUnixTimeSeconds()
        if ($porInstante.ContainsKey($clave)) { throw 'Métrica con marca de tiempo duplicada.' }
        $porInstante[$clave] = $p
    }
    $conteos = @{ correcto = 0; degradado_o_caido = 0; sin_muestra = 0 }
    $noCorrectos = [Collections.Generic.List[object]]::new()
    $caidaMetrica = 0.0; $caidaTotal = 0.0; $caidaFuera = 0.0
    for ($t = $Inicio; $t -lt $Fin; $t = $t.AddMinutes(5)) {
        $p = $porInstante[$t.ToUnixTimeSeconds()]
        $media = $null; $cuenta = $null
        if ($null -ne $p) { $media = $p['average']; $cuenta = $p['count'] }
        if ($null -ne $media -and ([double]::IsNaN([double]$media) -or $media -lt 0 -or $media -gt 100)) {
            throw 'HealthCheckStatus fuera del rango 0..100.'
        }
        if ($null -ne $cuenta -and ([double]::IsNaN([double]$cuenta) -or $cuenta -lt 0)) { throw 'Count inválido.' }
        $estado = if ($null -eq $media -or $null -eq $cuenta -or $cuenta -eq 0) { 'sin_muestra' } `
            elseif ($media -eq 100) { 'correcto' } else { 'degradado_o_caido' }
        $conteos[$estado]++
        $proporcion = if ($estado -eq 'sin_muestra') { 1.0 } else { (100.0 - $media) / 100.0 }
        $m = Get-Solapamiento $t $t.AddMinutes(5) $mantenimiento
        $r = Get-Solapamiento $t $t.AddMinutes(5) $registradas
        $rm = Get-Solapamiento $t $t.AddMinutes(5) $intersecciones
        # La caída registrada ocupa todo su tramo; fuera de ella, la métrica se prorratea.
        $caida = 5 * $proporcion + (1 - $proporcion) * $r
        $fuera = $caida - ($proporcion * $m + (1 - $proporcion) * $rm)
        $caidaMetrica += 5 * $proporcion; $caidaTotal += $caida; $caidaFuera += $fuera
        if ($estado -ne 'correcto') {
            $noCorrectos.Add([ordered]@{
                inicio = $t.ToString('o'); fin = $t.AddMinutes(5).ToString('o')
                estado = $estado; media = $media; muestras = $cuenta
                caida_metrica_min = 5 * $proporcion; mantenimiento_min = $m
                caida_registrada_min = $r; caida_total_min = $caida; caida_fuera_mantenimiento_min = $fuera
            })
        }
    }
    $minutos = ($Fin - $Inicio).TotalMinutes
    $minMantenimiento = Get-Solapamiento $Inicio $Fin $mantenimiento
    $denominador = $minutos - $minMantenimiento
    if ($denominador -le 0) { throw 'RNF-02 no es calculable: el mantenimiento cubre todo el mes.' }
    $rnf = 100 * (1 - $caidaFuera / $denominador)
    $evaluacion = Get-Evaluacion $rnf
    return [ordered]@{
        mes = $Inicio.ToString('yyyy-MM'); inicio_lima = $Inicio.ToString('o'); fin_lima_exclusivo = $Fin.ToString('o')
        intervalo = 'PT5M'; clasificacion = $conteos; intervalos_esperados = [int]($minutos / 5)
        puntos_recibidos_en_mes = $porInstante.Count
        totales = [ordered]@{
            minutos_mes = $minutos; mantenimiento_min = [math]::Round($minMantenimiento, 6)
            denominador_rnf02_min = [math]::Round($denominador, 6)
            caida_metrica_min = [math]::Round($caidaMetrica, 6)
            caida_registrada_min = [math]::Round((Get-Solapamiento $Inicio $Fin $registradas), 6)
            caida_registrada_adicional_min = [math]::Round(($caidaTotal - $caidaMetrica), 6)
            caida_peor_caso_min = [math]::Round($caidaTotal, 6)
            caida_fuera_mantenimiento_min = [math]::Round($caidaFuera, 6)
            disponibilidad_peor_caso_pct = [math]::Round((100 * (1 - $caidaTotal / $minutos)), 9)
            disponibilidad_rnf02_pct = [math]::Round($rnf, 9)
        }
        evaluacion = $evaluacion.nivel; codigo_salida = $evaluacion.codigo
        ventanas = @($detalleVentanas); intervalos_no_correctos = $noCorrectos.ToArray()
        criterios = @('Sin muestra (punto ausente, Average nulo o Count ausente/cero) = 5 min de caída.',
            'Media <100: (100-media)/100 * 5 min; prorrateo uniforme dentro del intervalo.',
            'Ventanas y caídas registradas recortadas al mes y unidas sin duplicar minutos.',
            'Nivel y código según RNF-02 sin redondear; peor caso sin excluir mantenimiento.',
            'Métrica de plataforma, no medición externa; UptimeRobot no consultado.')
    }
}

function Assert-Cercano([double]$Real, [double]$Esperado, [string]$Caso) {
    if ([math]::Abs($Real - $Esperado) -gt 0.000001) { throw "Simulación $Caso`: esperado $Esperado, obtenido $Real." }
}

function Assert-Rechaza([scriptblock]$Accion, [string]$Caso) {
    $rechazo = $false
    try { $null = & $Accion } catch { $rechazo = $true }
    if (-not $rechazo) { throw "Simulación $Caso`: debía rechazar los datos." }
}

function Invoke-Simulacion([DateTimeOffset]$Inicio, [DateTimeOffset]$Fin) {
    $puntos = [Collections.Generic.List[object]]::new()
    for ($t = $Inicio; $t -lt $Fin; $t = $t.AddMinutes(5)) {
        $puntos.Add(@{ timeStamp = $t.ToString('o'); average = 100; count = 5 })
    }
    $puntos[1].average = 50; $puntos[2].average = 0
    $puntos[3].average = $null; $puntos[4].count = 0
    $puntos.RemoveAt(5) # Punto ausente también es sin muestra.
    $ventanas = @(
        @{ inicio = $Inicio.AddMinutes(-2); fin = $Inicio.AddMinutes(7); motivo = 'Prueba'; fuente = 'Simulación' },
        @{ inicio = $Inicio.AddMinutes(6); fin = $Inicio.AddMinutes(11); motivo = 'Solape'; fuente = 'Simulación' },
        @{ inicio = $Inicio.AddMinutes(8); fin = $Inicio.AddMinutes(13); motivo = 'Caída'; fuente = 'Simulación'; tipo = 'caida-registrada' },
        @{ inicio = $Inicio.AddMinutes(9); fin = $Inicio.AddMinutes(14); motivo = 'Caída solapada'; fuente = 'Simulación'; tipo = 'caida-registrada' },
        @{ inicio = $Fin.AddMinutes(-1); fin = $Fin.AddMinutes(1); motivo = 'Fin del mes'; fuente = 'Simulación' }
    )
    $r = Get-Conciliacion $Inicio $Fin $puntos.ToArray() $ventanas
    $minutos = ($Fin - $Inicio).TotalMinutes
    Assert-Cercano $r.clasificacion.correcto ($minutos / 5 - 5) 'correctos'
    Assert-Cercano $r.clasificacion.degradado_o_caido 2 'degradados/caídos'
    Assert-Cercano $r.clasificacion.sin_muestra 3 'sin muestra (null, Count cero y punto ausente)'
    Assert-Cercano $r.totales.caida_metrica_min 22.5 'caída proporcional'
    Assert-Cercano $r.totales.mantenimiento_min 12 'unión y recorte del mantenimiento'
    Assert-Cercano $r.totales.caida_registrada_min 6 'unión de caídas registradas'
    Assert-Cercano $r.totales.caida_peor_caso_min 23.5 'solape métrica/registro'
    Assert-Cercano $r.totales.caida_fuera_mantenimiento_min 19 'solape parcial con mantenimiento'
    Assert-Cercano $r.totales.disponibilidad_peor_caso_pct (100 * (1 - 23.5 / $minutos)) 'fórmula peor caso'
    Assert-Cercano $r.totales.disponibilidad_rnf02_pct (100 * (1 - 19 / ($minutos - 12))) 'fórmula RNF-02'
    foreach ($caso in @(@(100, 0), @(99, 0), @(98.999999, 1), @(98, 1), @(97.999999, 2), @(0, 2))) {
        Assert-Cercano (Get-Evaluacion $caso[0]).codigo $caso[1] 'umbral y salida'
    }
    # Serie vacía válida: todos los intervalos son sin muestra; nunca disponibilidad ficticia 100 %.
    $vacia = Get-Conciliacion $Inicio $Inicio.AddMinutes(10) @() @()
    Assert-Cercano $vacia.totales.caida_peor_caso_min 10 'serie vacía'
    Assert-Cercano $vacia.codigo_salida 2 'ERROR sin muestras'
    $sinCount = Get-Conciliacion $Inicio $Inicio.AddMinutes(5) @(@{ timeStamp = $Inicio; average = 100 }) @()
    Assert-Cercano $sinCount.clasificacion.sin_muestra 1 'Count ausente'
    $extremo = Get-Conciliacion $Inicio $Inicio.AddMinutes(5) @(
        @{ timeStamp = $Inicio.UtcDateTime; average = 100; count = 5 },
        @{ timeStamp = $Inicio.AddMinutes(5); average = 0; count = 5 }
    ) @()
    Assert-Cercano $extremo.totales.caida_peor_caso_min 0 'UTC equivalente y fin exclusivo'
    Assert-Rechaza { Get-Conciliacion $Inicio $Fin @($puntos[0], $puntos[0]) @() } 'marca duplicada'
    Assert-Rechaza { Get-Conciliacion $Inicio $Fin @(@{ timeStamp = $Inicio.AddSeconds(1) }) @() } 'fuera de PT5M'
    Assert-Rechaza { Get-Conciliacion $Inicio $Fin @(@{ timeStamp = $Inicio; average = 101; count = 5 }) @() } 'media inválida'
    Assert-Rechaza { ConvertTo-Instante ([DateTime]::new(2026, 11, 1)) } 'fecha sin desfase'
    Assert-Rechaza { Get-Conciliacion $Inicio $Fin @() @(@{ inicio = $Inicio; fin = $Inicio; motivo = 'Prueba'; fuente = 'Simulación' }) } 'ventana inválida'
    Assert-Rechaza { Get-Conciliacion $Inicio $Fin @() @(@{ inicio = $Inicio; fin = $Fin; motivo = 'Prueba'; fuente = 'Simulación' }) } 'denominador nulo'
    $r['pruebas_simuladas'] = 26
    return $r
}

try {
    $Dir = Get-DirOperacion $Dir
    $carpeta = Join-Path $Dir 'disponibilidad'
    New-Item -ItemType Directory -Force -Path $carpeta | Out-Null
    $inicio = [DateTimeOffset]::ParseExact("$Mes-01T00:00:00-05:00", 'yyyy-MM-ddTHH:mm:sszzz', [Globalization.CultureInfo]::InvariantCulture)
    $fin = $inicio.AddMonths(1)
    if ($Simular) {
        $resultado = Invoke-Simulacion $inicio $fin
        $resultado['origen'] = 'SIMULACION SIN RED'
        $nombre = "disponibilidad-simulada-$Mes.json"
    } else {
        if ($fin -gt [DateTimeOffset]::UtcNow) { throw 'Solo se concilian meses completos ya terminados en Lima.' }
        Assert-SesionAzure
        $env:MSYS_NO_PATHCONV = '1'
        $idApp = az webapp show -g $Config.GrupoRecursos -n $Config.App --query id -o tsv 2>$null
        if ($LASTEXITCODE -ne 0 -or -not $idApp) { throw 'No se pudo consultar el identificador de App Service.' }
        $salida = az monitor metrics list --resource $idApp --metrics HealthCheckStatus `
            --start-time $inicio.UtcDateTime.ToString('yyyy-MM-ddTHH:mm:ssZ') `
            --end-time $fin.UtcDateTime.ToString('yyyy-MM-ddTHH:mm:ssZ') `
            --interval PT5M --aggregation Average Count -o json 2>$null
        if ($LASTEXITCODE -ne 0) { throw 'Azure Monitor no respondió a la consulta HealthCheckStatus (PT5M).' }
        $json = $salida | ConvertFrom-Json -AsHashtable
        if ($json['interval'] -ne 'PT5M' -or @($json['value']).Count -ne 1 -or $json.value[0].name.value -ne 'HealthCheckStatus') {
            throw 'Respuesta inesperada de Azure Monitor: métrica o granularidad incorrectas.'
        }
        $series = @($json.value[0].timeseries)
        if ($series.Count -gt 1) { throw 'Se esperaba una única serie agregada de HealthCheckStatus.' }
        $puntos = if ($series.Count -eq 1 -and $series[0]) { @($series[0].data) } else { @() }
        $archivoVentanas = Join-Path $Config.Repositorio 'docs\v2\operacion\ventanas-mantenimiento.json'
        $ventanas = @(Get-Content -LiteralPath $archivoVentanas -Raw | ConvertFrom-Json -AsHashtable)
        $resultado = Get-Conciliacion $inicio $fin $puntos $ventanas
        $resultado['origen'] = "Azure Monitor / $($Config.App) / HealthCheckStatus / Average Count"
        $resultado['ventanas_sha256'] = (Get-FileHash -LiteralPath $archivoVentanas -Algorithm SHA256).Hash
        $nombre = "disponibilidad-$Mes.json"
    }
    $resultado['generado_utc'] = [DateTimeOffset]::UtcNow.ToString('o')
    $archivo = Join-Path $carpeta $nombre
    $resultado | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $archivo -Encoding utf8
    $totales = $resultado.totales
    Write-Registro -Nivel $resultado.evaluacion -Evento 'disponibilidad.mensual' `
        -Mensaje "$Mes`: peor caso $($totales.disponibilidad_peor_caso_pct) %, RNF-02 $($totales.disponibilidad_rnf02_pct) %; informe $archivo." `
        -Datos @{ mes = $Mes; rnf02_pct = $totales.disponibilidad_rnf02_pct; peor_caso_pct = $totales.disponibilidad_peor_caso_pct; simulado = [bool]$Simular } -Dir $Dir
    $resultado.totales
    if ($Simular) { Write-Host "Simulación: $($resultado.pruebas_simuladas) comprobaciones correctas, sin red." }
    exit $resultado.codigo_salida
} catch {
    if ($Dir -and (Test-Path (Join-Path $Dir 'registros'))) {
        Write-Registro -Nivel ERROR -Evento 'disponibilidad.fallo' -Mensaje $_.Exception.Message -Dir $Dir
    } else { Write-Error $_.Exception.Message -ErrorAction Continue }
    exit 2
}
