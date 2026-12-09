# Regresión sin red ni cambios en el Programador: simulación, errores de CLI y XML mensual.
# Ejecutar con pwsh -NoProfile -File tools/v2/operacion/probar-disponibilidad.ps1.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version 3
$directorio = Join-Path ([IO.Path]::GetTempPath()) ('barberia-disponibilidad-pruebas-' + [guid]::NewGuid())
$scriptMensual = Join-Path $PSScriptRoot 'disponibilidad-mensual.ps1'
$comprobaciones = 0
foreach ($caso in @(@('2026-11', 43200), @('2028-02', 41760), @('2026-12', 44640))) {
    & $scriptMensual -Mes $caso[0] -Dir $directorio -Simular | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Simulación fallida: $($caso[0])." }
    $r = Get-Content (Join-Path $directorio "disponibilidad\disponibilidad-simulada-$($caso[0]).json") -Raw | ConvertFrom-Json
    if ($r.totales.minutos_mes -ne $caso[1] -or $r.pruebas_simuladas -ne 26) { throw 'Calendario o simulación incorrectos.' }
    $comprobaciones += 27
}
foreach ($mesInvalido in '2026-13', '2099-01') {
    & $scriptMensual -Mes $mesInvalido -Dir $directorio | Out-Null
    if ($LASTEXITCODE -ne 2) { throw 'Mes inválido o no cerrado aceptado.' }
    $comprobaciones++
}

# Sombras locales de az: no se ejecuta la CLI ni se necesita sesión/red.
function az {
    if ($args[0] -eq 'account') { $global:LASTEXITCODE = 0; return }
    if ($args[0] -eq 'webapp') { $global:LASTEXITCODE = 0; return '/recurso-simulado' }
    $global:LASTEXITCODE = 23
}
& $scriptMensual -Mes 2026-11 -Dir $directorio | Out-Null
if ($LASTEXITCODE -ne 2 -or (Test-Path (Join-Path $directorio 'disponibilidad\disponibilidad-2026-11.json'))) {
    throw 'Fallo de az monitor no detectado o guardado como éxito.'
}
$comprobaciones++
function az { $global:LASTEXITCODE = 23 }
& $scriptMensual -Mes 2026-11 -Dir $directorio | Out-Null
if ($LASTEXITCODE -ne 2) { throw 'Sesión Azure inválida aceptada.' }
$comprobaciones++

# Todas las llamadas que podrían registrar tareas están sustituidas. El COM solo valida XML
# con NewTask(0): no se conecta ni se llama a RegisterTask/ RegisterTaskDefinition.
$global:Bt200Capturadas = [Collections.Generic.List[string]]::new()
function New-ScheduledTaskAction {
    param($Execute, $Argument, $WorkingDirectory)
    [pscustomobject]@{ Execute = $Execute; Arguments = $Argument; WorkingDirectory = $WorkingDirectory }
}
function New-ScheduledTaskPrincipal { param($UserId, $LogonType, $RunLevel); [pscustomobject]@{ UserId = $UserId } }
function New-ScheduledTaskSettingsSet {
    param([switch]$StartWhenAvailable, $MultipleInstances, [switch]$AllowStartIfOnBatteries,
        [switch]$DontStopIfGoingOnBatteries, [switch]$RunOnlyIfNetworkAvailable, $ExecutionTimeLimit)
    [pscustomobject]@{ ExecutionTimeLimit = $ExecutionTimeLimit }
}
function New-ScheduledTaskTrigger {
    param([switch]$Once, [switch]$Daily, [switch]$Weekly, $At, $RepetitionInterval, $DaysOfWeek)
    [pscustomobject]@{ At = $At }
}
function Register-ScheduledTask {
    param($TaskPath, $TaskName, $Xml, $Action, $Trigger, $Settings, $Principal, $Description, [switch]$Force)
    $global:Bt200Capturadas.Add($TaskName)
    if ($TaskName -ne 'Disponibilidad') { return }
    $servicio = New-Object -ComObject Schedule.Service
    $tarea = $servicio.NewTask(0)
    $tarea.XmlText = $Xml
    if ($tarea.Triggers.Count -ne 1 -or $tarea.Triggers.Item(1).Type -ne 4) { throw 'Falta disparador mensual.' }
    $mensual = $tarea.Triggers.Item(1)
    if ($mensual.DaysOfMonth -ne 1 -or $mensual.MonthsOfYear -ne 4095 -or $mensual.StartBoundary -notmatch 'T07:30:00$') {
        throw 'Día/meses/hora incorrectos.'
    }
    if (-not $tarea.Settings.StartWhenAvailable -or -not $tarea.Settings.RunOnlyIfNetworkAvailable -or
        $tarea.Settings.MultipleInstances -ne 2 -or $tarea.Settings.ExecutionTimeLimit -ne 'PT10M') { throw 'Opciones incorrectas.' }
    if ($tarea.Principal.LogonType -ne 3 -or $tarea.Principal.RunLevel -ne 0 -or
        $tarea.Settings.DisallowStartIfOnBatteries -or $tarea.Settings.StopIfGoingOnBatteries) { throw 'Principal o batería incorrectos.' }
    if ($tarea.Actions.Item(1).Arguments -notlike '*--headless*disponibilidad-mensual.ps1*' -or
        $tarea.Actions.Item(1).Arguments -like '*-Mes *') { throw 'Acción mensual incorrecta.' }
}
function Get-ScheduledTask { [CmdletBinding()]param($TaskPath); return @() }
& (Join-Path $PSScriptRoot 'instalar-tareas.ps1') -Dir $directorio
if (($global:Bt200Capturadas -join ',') -ne 'Salud,Metricas,Respaldo,Disponibilidad') { throw 'Lista de tareas incorrecta.' }
$comprobaciones += 6
$eventos = @(Get-ChildItem (Join-Path $directorio 'registros') -Filter '*.jsonl' | Get-Content | ConvertFrom-Json)
if (@($eventos | Where-Object { $_.'event.action' -eq 'disponibilidad.mensual' -and $_.'log.level' -eq 'INFO' -and $_.'labels.simulado' }).Count -ne 3) {
    throw 'Eventos ECS de simulación incorrectos.'
}
$comprobaciones++
Write-Host "$($comprobaciones) comprobaciones correctas; ninguna consulta de red ni tarea instalada/modificada. Informes: $directorio"
