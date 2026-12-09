# Instala, muestra o retira las tareas programadas de operación de BarberIA en el Programador de
# tareas de Windows (equivalente a cron en este equipo). Carpeta \BarberIA\ del usuario actual, sin
# privilegios de administrador y sin guardar contraseñas (se ejecutan con la sesión iniciada).
#   Salud     cada 15 min       vigilar-salud.ps1        (salud y tiempo de respuesta)
#   Metricas  diaria 07:00      metricas-azure.ps1       (métricas clave de 24 h y umbrales)
#   Respaldo  domingo 03:00     respaldo-produccion.ps1  (copia lógica + verificación + retención)
# Si el equipo estaba apagado a la hora prevista, la tarea se ejecuta al volver (StartWhenAvailable).
# Uso: pwsh -File tools/v2/operacion/instalar-tareas.ps1 [-Mostrar | -Desinstalar] [-Dir D:\Operaciones\BarberIA]
param([switch]$Mostrar, [switch]$Desinstalar, [string]$Dir)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$ruta = '\BarberIA\'

if ($Mostrar) {
    Get-ScheduledTask -TaskPath $ruta -ErrorAction SilentlyContinue | ForEach-Object {
        $i = $_ | Get-ScheduledTaskInfo
        [pscustomobject]@{ Tarea = $_.TaskName; Estado = $_.State; UltimaEjecucion = $i.LastRunTime; Resultado = $i.LastTaskResult; Proxima = $i.NextRunTime }
    } | Format-Table -AutoSize
    return
}
if ($Desinstalar) {
    Get-ScheduledTask -TaskPath $ruta -ErrorAction SilentlyContinue | Unregister-ScheduledTask -Confirm:$false
    Write-Host 'Tareas de \BarberIA\ retiradas.'
    return
}

$Dir = Get-DirOperacion $Dir
$pwsh = (Get-Command pwsh).Source
# conhost --headless evita que aparezca una ventana de consola en cada ejecución (Windows 11).
$conhost = Join-Path $env:SystemRoot 'System32\conhost.exe'
function New-Accion([string]$script, [string]$extra = '') {
    $arg = "--headless `"$pwsh`" -NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$(Join-Path $PSScriptRoot $script)`" -Dir `"$Dir`" $extra"
    return New-ScheduledTaskAction -Execute $conhost -Argument $arg.Trim() -WorkingDirectory $PSScriptRoot
}
$principal = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited
function New-Ajustes([int]$minutos) {
    return New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew -AllowStartIfOnBatteries `
        -DontStopIfGoingOnBatteries -RunOnlyIfNetworkAvailable -ExecutionTimeLimit (New-TimeSpan -Minutes $minutos)
}

$tareas = @(
    @{ Nombre = 'Salud'; Accion = (New-Accion 'vigilar-salud.ps1'); Ajustes = (New-Ajustes 5)
       Disparador = (New-ScheduledTaskTrigger -Once -At (Get-Date).Date.AddMinutes([math]::Ceiling((Get-Date).TimeOfDay.TotalMinutes / 15) * 15) -RepetitionInterval (New-TimeSpan -Minutes 15))
       Descripcion = 'BarberIA: salud y tiempo de respuesta de producción cada 15 min (tools/v2/operacion/vigilar-salud.ps1).' },
    @{ Nombre = 'Metricas'; Accion = (New-Accion 'metricas-azure.ps1'); Ajustes = (New-Ajustes 10)
       Disparador = (New-ScheduledTaskTrigger -Daily -At '07:00')
       Descripcion = 'BarberIA: métricas clave de Azure Monitor de las últimas 24 h y umbrales (tools/v2/operacion/metricas-azure.ps1).' },
    @{ Nombre = 'Respaldo'; Accion = (New-Accion 'respaldo-produccion.ps1'); Ajustes = (New-Ajustes 60)
       Disparador = (New-ScheduledTaskTrigger -Weekly -DaysOfWeek Sunday -At '03:00')
       Descripcion = 'BarberIA: respaldo lógico semanal de la base de producción, verificación y retención de 8 semanas (tools/v2/operacion/respaldo-produccion.ps1).' }
)
foreach ($t in $tareas) {
    Register-ScheduledTask -TaskPath $ruta -TaskName $t.Nombre -Action $t.Accion -Trigger $t.Disparador -Settings $t.Ajustes `
        -Principal $principal -Description $t.Descripcion -Force | Out-Null
    Write-Registro -Nivel INFO -Evento 'tareas.instalada' -Mensaje "Tarea programada $ruta$($t.Nombre) instalada." -Dir $Dir
}
& $PSCommandPath -Mostrar
