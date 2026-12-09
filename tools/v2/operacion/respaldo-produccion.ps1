# Respaldo lógico programado de la base de producción (semanal, Programador de tareas), segunda
# ubicación además de las copias automáticas de Azure (PITR, 7 días). V2-DA-174.
#
# Pasos: regla TEMPORAL del cortafuegos para la IP pública actual → recuentos por tabla (una sesión
# por contexto) → pg_dump del esquema, de los datos de plataforma y de los datos de cada barbería
# (RLS forzada: una copia por negocio con app.negocio_id) → recuentos de nuevo (deben coincidir) →
# manifiesto con SHA-256 → retirada comprobada de la regla (en finally, con reintentos) →
# verificación de restauración → retención (solo si la verificación es correcta).
#
# Consistencia: cada pg_dump es una transacción propia; la comparación de recuentos antes/después
# detecta altas y bajas durante la copia, pero no modificaciones (UPDATE). Por eso se ejecuta de
# madrugada; la copia consistente a un instante la da el PITR de Azure.
#
# La contraseña del rol se lee de un archivo fuera de Git y solo vive en el entorno de este proceso.
# Uso: pwsh -File tools/v2/operacion/respaldo-produccion.ps1 [-Dir D:\Operaciones\BarberIA]
#        [-RetencionSemanas 8] [-SinVerificar]
param(
    [string]$Dir,
    [ValidateRange(1, 520)][int]$RetencionSemanas = 8,
    [switch]$SinVerificar,
    [string]$ArchivoClave,
    [string]$Certificado
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$Dir = Get-DirOperacion $Dir
if (-not $ArchivoClave) { $ArchivoClave = Join-Path $Config.Repositorio '.local\demo-azure\migraciones.secreto' }
if (-not $Certificado) { $Certificado = Join-Path $Config.Repositorio '.local\demo-azure\azure-postgresql-raices.pem' }
foreach ($f in $ArchivoClave, $Certificado) { if (-not (Test-Path $f)) { throw "Falta el archivo requerido: $(Split-Path $f -Leaf)" } }

$g = $Config.GrupoRecursos; $s = $Config.Servidor; $regla = 'respaldo-programado'
$bin = $Config.BinPg
$sello = Get-Date -Format 'yyyyMMdd-HHmmss'
$destino = Join-Path $Dir "respaldos\$sello"
$bloqueo = Join-Path $Dir 'respaldos\.respaldo.lock'
$reloj = [Diagnostics.Stopwatch]::StartNew()

function Test-ReglaAbierta {
    # Devuelve $true/$false, o lanza si no se puede consultar (nunca se da por cerrada sin comprobarlo).
    $r = az postgres flexible-server firewall-rule list -g $g -s $s --query "[?name=='$regla'].name" -o tsv 2>$null
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo consultar el cortafuegos.' }
    return [bool]$r
}
function Close-Regla {
    for ($i = 1; $i -le 3; $i++) {
        az postgres flexible-server firewall-rule delete -g $g -s $s -n $regla --yes -o none 2>$null
        try { if (-not (Test-ReglaAbierta)) { return $true } } catch { }
        Start-Sleep -Seconds (10 * $i)
    }
    return $false
}

# Bloqueo con PID y fecha. Un bloqueo huérfano (proceso inexistente o > 2 h) se retira con aviso.
if (Test-Path $bloqueo) {
    $info = Get-Content (Join-Path $bloqueo 'pid.txt') -ErrorAction SilentlyContinue
    $pidPrevio = if ($info) { [int]($info -split ' ')[0] } else { 0 }
    $vivo = $pidPrevio -and (Get-Process -Id $pidPrevio -ErrorAction SilentlyContinue)
    if ($vivo -and ((Get-Date) - (Get-Item $bloqueo).CreationTime).TotalHours -lt 2) {
        Write-Registro -Nivel ERROR -Evento 'respaldo.bloqueado' -Mensaje "Hay otro respaldo en curso (PID $pidPrevio)." -Dir $Dir; exit 1
    }
    Write-Registro -Nivel WARN -Evento 'respaldo.bloqueo_huerfano' -Mensaje 'Se retira un bloqueo de una ejecución interrumpida.' -Dir $Dir
    Remove-Item $bloqueo -Recurse -Force
}
New-Item -ItemType Directory -Path $bloqueo | Out-Null
"$PID $(Get-Date -Format o)" | Set-Content (Join-Path $bloqueo 'pid.txt')

function Invoke-Psql([string]$sql, [string]$opciones = '') {
    $env:PGOPTIONS = $opciones
    $r = & "$bin\psql.exe" -X -A -t -F "`t" -v ON_ERROR_STOP=1 -c $sql 2>&1
    if ($LASTEXITCODE -ne 0) { throw "psql falló (código $LASTEXITCODE)." }
    return @($r | Where-Object { $_ -ne '' })
}
function Get-Recuentos([string[]]$tablasRls, [string[]]$tablasPlataforma, [string[]]$negocios) {
    # Una sola consulta por contexto (plataforma y cada negocio) en lugar de una conexión por tabla.
    function Consulta([string[]]$tablas) { ($tablas | ForEach-Object { "select '$_', count(*) from public.""$_""" }) -join ' union all ' }
    $filas = [ordered]@{}
    foreach ($fila in (Invoke-Psql (Consulta $tablasPlataforma))) { $t, $n = $fila -split "`t"; $filas[$t] = [long]$n }
    foreach ($t in $tablasRls) { $filas[$t] = 0L }
    foreach ($id in $negocios) {
        foreach ($fila in (Invoke-Psql (Consulta $tablasRls) "-c app.negocio_id=$id")) { $t, $n = $fila -split "`t"; $filas[$t] += [long]$n }
    }
    return $filas
}

$exito = $false; $reglaCreada = $false; $codigo = 1
try {
    Assert-SesionAzure
    if (Test-ReglaAbierta) { Write-Registro -Nivel WARN -Evento 'respaldo.cortafuegos' -Mensaje "La regla «$regla» seguía abierta (ejecución anterior interrumpida); se reutiliza y se retirará al terminar." -Dir $Dir }
    $ip = (Invoke-RestMethod -Uri 'https://api.ipify.org' -TimeoutSec 20).Trim()
    if ($ip -notmatch '^\d{1,3}(\.\d{1,3}){3}$') { throw 'No se pudo obtener la IP pública.' }
    $reglaCreada = $true
    az postgres flexible-server firewall-rule create -g $g -s $s -n $regla --start-ip-address $ip --end-ip-address $ip -o none
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo crear la regla temporal del cortafuegos.' }
    Write-Registro -Nivel INFO -Evento 'respaldo.cortafuegos' -Mensaje "Regla temporal «$regla» abierta para la IP pública actual." -Dir $Dir
    Start-Sleep -Seconds 30   # propagación de la regla

    $env:PGHOST = "$s.postgres.database.azure.com"; $env:PGPORT = '5432'; $env:PGDATABASE = $Config.Base
    $env:PGUSER = $Config.RolRespaldo; $env:PGSSLMODE = 'verify-full'; $env:PGSSLROOTCERT = $Certificado
    $env:PGCONNECT_TIMEOUT = '20'
    $env:PGPASSWORD = (Get-Content -LiteralPath $ArchivoClave -TotalCount 1).Trim()

    $sqlTablas = "select c.relname from pg_class c where c.relnamespace='public'::regnamespace and c.relkind in ('r','p') and c.relrowsecurity = {0} order by 1"
    $tablasRls = @(Invoke-Psql ($sqlTablas -f 'true'))
    $tablasPlataforma = @(Invoke-Psql ($sqlTablas -f 'false'))
    foreach ($t in $tablasRls + $tablasPlataforma) { if ($t -notmatch '^[a-z0-9_]+$') { throw "Nombre de tabla inesperado: $t" } }
    $negocios = @(Invoke-Psql 'select id from negocio order by id')
    foreach ($id in $negocios) { if ($id -notmatch '^\d+$') { throw 'Identificador de negocio inesperado.' } }
    $flyway = @(Invoke-Psql 'select max(version::int) from flyway_schema_history where version is not null and success')[0]

    $antes = Get-Recuentos $tablasRls $tablasPlataforma $negocios
    New-Item -ItemType Directory -Path $destino | Out-Null
    $env:PGOPTIONS = ''
    & "$bin\pg_dump.exe" -w -Fc --schema-only --file="$destino\esquema.dump"
    if ($LASTEXITCODE -ne 0) { throw 'pg_dump del esquema falló.' }
    $excluir = @($tablasRls | ForEach-Object { "--exclude-table=public.""$_""" })
    & "$bin\pg_dump.exe" -w -Fc --data-only --enable-row-security @excluir --file="$destino\plataforma.dump"
    if ($LASTEXITCODE -ne 0) { throw 'pg_dump de los datos de plataforma falló.' }
    $incluir = @($tablasRls | ForEach-Object { "--table=public.""$_""" })
    foreach ($id in $negocios) {
        $env:PGOPTIONS = "-c app.negocio_id=$id"
        & "$bin\pg_dump.exe" -w -Fc --data-only --enable-row-security @incluir --file="$destino\negocio-$id.dump"
        if ($LASTEXITCODE -ne 0) { throw "pg_dump de los datos del negocio $id falló." }
    }
    $env:PGOPTIONS = ''
    $despues = Get-Recuentos $tablasRls $tablasPlataforma $negocios
    $cambios = @($antes.Keys | Where-Object { $antes[$_] -ne $despues[$_] })
    if ($cambios.Count -gt 0) { throw "Cambiaron los recuentos durante la copia ($($cambios -join ', ')); se repetirá en la próxima ejecución." }

    $antes.GetEnumerator() | ForEach-Object { "{0}`t{1}" -f $_.Key, $_.Value } | Set-Content "$destino\recuentos.tsv" -Encoding utf8
    $archivos = Get-ChildItem $destino -Filter *.dump | ForEach-Object {
        [ordered]@{ archivo = $_.Name; bytes = $_.Length; sha256 = (Get-FileHash $_.FullName -Algorithm SHA256).Hash }
    }
    $manifiesto = [ordered]@{
        fecha_lima = Get-HoraLima; base = $Config.Base; servidor = $s; flyway = [int]$flyway
        negocios = $negocios.Count; tablas = $antes.Count; filas = [long]($antes.Values | Measure-Object -Sum).Sum
        tablas_rls = $tablasRls.Count; archivos = $archivos; segundos = [math]::Round($reloj.Elapsed.TotalSeconds, 1)
    }
    $manifiesto | ConvertTo-Json -Depth 4 | Set-Content "$destino\manifiesto.json" -Encoding utf8
    $exito = $true
    Write-Registro -Nivel INFO -Evento 'respaldo.ok' -Mensaje ("Respaldo $sello válido: {0} tablas, {1} filas, {2} negocios, Flyway {3}, {4} s." -f $manifiesto.tablas, $manifiesto.filas, $manifiesto.negocios, $flyway, $manifiesto.segundos) -Datos @{ carpeta = $sello } -Dir $Dir
} catch {
    Write-Registro -Nivel ERROR -Evento 'respaldo.fallo' -Mensaje $_.Exception.Message -Dir $Dir
    if (Test-Path $destino) { Rename-Item $destino "$sello-FALLIDO" -ErrorAction SilentlyContinue }
} finally {
    Remove-Item Env:PGPASSWORD, Env:PGOPTIONS -ErrorAction SilentlyContinue
    if ($reglaCreada) {
        if (Close-Regla) {
            Write-Registro -Nivel INFO -Evento 'respaldo.cortafuegos' -Mensaje "Regla temporal «$regla» retirada (comprobado)." -Dir $Dir
        } else {
            $exito = $false
            Write-Registro -Nivel ERROR -Evento 'respaldo.cortafuegos' -Mensaje "No se pudo comprobar la retirada de la regla «$regla»: retírela a mano." -Dir $Dir
        }
    }
    Remove-Item $bloqueo -Recurse -Force -ErrorAction SilentlyContinue
}
if (-not $exito) { exit 1 }

if ($SinVerificar) {
    Write-Registro -Nivel WARN -Evento 'retencion' -Mensaje 'Retención omitida: el respaldo no se verificó (-SinVerificar).' -Dir $Dir
    exit 0
}
& (Join-Path $PSScriptRoot 'verificar-respaldo.ps1') -Dir $Dir -Carpeta $destino
if ($LASTEXITCODE -ne 0) { Write-Registro -Nivel WARN -Evento 'retencion' -Mensaje 'Retención omitida: la verificación no fue correcta.' -Dir $Dir; exit 1 }

# Retención (solo tras una copia verificada): carpetas con el patrón de sello, más antiguas que N semanas.
$limite = (Get-Date).AddDays(-7 * $RetencionSemanas)
Get-ChildItem (Join-Path $Dir 'respaldos') -Directory |
    Where-Object { $_.Name -match '^\d{8}-\d{6}(-FALLIDO)?$' -and $_.FullName -ne $destino -and -not $_.LinkType -and $_.LastWriteTime -lt $limite } |
    ForEach-Object { Remove-Item $_.FullName -Recurse -Force; Write-Registro -Nivel INFO -Evento 'retencion' -Mensaje "Respaldo antiguo eliminado: $($_.Name)" -Dir $Dir }
exit 0
