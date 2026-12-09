# Funciones comunes de las tareas de operación de BarberIA (monitoreo y mantenimiento, V2-DA-174).
# Se carga con «. $PSScriptRoot\comun.ps1». No contiene secretos: las claves se leen de archivos
# fuera de Git (.local/) y solo viven en variables del proceso.
Set-StrictMode -Version 3

$script:Config = [ordered]@{
    GrupoRecursos = 'rg-barberturno-prod'
    App           = 'barberturno-web-202610'
    Servidor      = 'pg-barberturno-202610'
    Base          = 'barberturno_v2_demo'
    RolRespaldo   = 'bt_v2_demo'
    Url           = 'https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net'
    BinPg         = 'C:\Program Files\PostgreSQL\18\bin'
    Repositorio   = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
}

<#
.SYNOPSIS
Devuelve (y crea si falta) la carpeta de operación fuera del repositorio, con sus subcarpetas
registros, salud, metricas y respaldos.
#>
function Get-DirOperacion {
    param([string]$Dir)
    if (-not $Dir) { $Dir = if ($env:BT_OPERACION_DIR) { $env:BT_OPERACION_DIR } else { 'D:\Operaciones\BarberIA' } }
    # Rutas canónicas: un -Dir relativo o con «..» no debe colarse dentro del repositorio.
    $Dir = [IO.Path]::GetFullPath($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Dir))
    $repo = [IO.Path]::GetFullPath($script:Config.Repositorio).TrimEnd('\') + '\'
    if (($Dir.TrimEnd('\') + '\').StartsWith($repo, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'La carpeta de operación debe estar fuera del repositorio.'
    }
    foreach ($sub in 'registros', 'salud', 'metricas', 'respaldos') {
        New-Item -ItemType Directory -Force -Path (Join-Path $Dir $sub) | Out-Null
    }
    return $Dir
}

<#
.SYNOPSIS
Escribe un evento estructurado (JSON por línea, campos al estilo ECS como los registros de la
aplicación en producción) en registros/operacion-AAAA-MM.jsonl y lo muestra en la consola.
Niveles: DEBUG, INFO, WARN, ERROR.
#>
function Write-Registro {
    param(
        [Parameter(Mandatory)][ValidateSet('DEBUG', 'INFO', 'WARN', 'ERROR')][string]$Nivel,
        [Parameter(Mandatory)][string]$Evento,
        [Parameter(Mandatory)][string]$Mensaje,
        [hashtable]$Datos = @{},
        [Parameter(Mandatory)][string]$Dir
    )
    $ahora = [DateTimeOffset]::UtcNow
    $linea = [ordered]@{
        '@timestamp'   = $ahora.ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
        'log.level'    = $Nivel
        'service.name' = 'barberia-operacion'
        'event.action' = $Evento
        'host.name'    = $env:COMPUTERNAME
        'message'      = $Mensaje
    }
    foreach ($k in $Datos.Keys) { $linea["labels.$k"] = $Datos[$k] }
    $archivo = Join-Path $Dir ("registros\operacion-{0}.jsonl" -f $ahora.ToString('yyyy-MM'))
    ($linea | ConvertTo-Json -Compress -Depth 4) | Add-Content -Path $archivo -Encoding utf8
    Write-Host ("{0} {1,-5} {2}: {3}" -f $ahora.ToString('u'), $Nivel, $Evento, $Mensaje)
}

<#
.SYNOPSIS
Hora de Lima (UTC−5, sin horario de verano) en formato legible, para los CSV de evidencia.
#>
function Get-HoraLima {
    return [DateTimeOffset]::UtcNow.ToOffset([TimeSpan]::FromHours(-5)).ToString('yyyy-MM-dd HH:mm:ss')
}

<#
.SYNOPSIS
Comprueba que la CLI de Azure tiene una sesión válida; lanza una excepción si no la tiene.
#>
function Assert-SesionAzure {
    $null = az account show -o none 2>$null
    if ($LASTEXITCODE -ne 0) { throw 'La CLI de Azure no tiene sesión (ejecute «az login»).' }
}

<#
.SYNOPSIS
Elimina archivos de una carpeta que siguen un patrón y superan la antigüedad indicada (retención).
Solo actúa en el nivel indicado, sin descender ni seguir enlaces.
#>
function Remove-Antiguos {
    param([string]$Carpeta, [string]$Patron, [int]$Dias, [string]$Dir)
    $limite = (Get-Date).AddDays(-$Dias)
    Get-ChildItem -Path $Carpeta -Filter $Patron -File -ErrorAction SilentlyContinue |
        Where-Object { $_.LastWriteTime -lt $limite -and -not $_.LinkType } |
        ForEach-Object {
            Remove-Item -LiteralPath $_.FullName -Force
            Write-Registro -Nivel INFO -Evento 'retencion' -Mensaje "Eliminado por antigüedad: $($_.Name)" -Dir $Dir
        }
}
