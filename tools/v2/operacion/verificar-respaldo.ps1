# Verificación de un respaldo lógico, en dos niveles:
#  (1) siempre: restauración a SQL con pg_restore (decodifica el esquema y cuenta las filas de cada
#      tabla frente a recuentos.tsv), sin necesidad de base de datos;
#  (2) si hay credencial administrativa local (PGPASSFILE): restauración completa en una base NUEVA del
#      PostgreSQL 18 local (puerto 5433) en el mismo orden que el procedimiento de producción (pre-data,
#      datos de plataforma y de cada negocio, post-data), comparación tabla por tabla y eliminación de la
#      base temporal (si falla, se conserva para diagnóstico).
# Uso: pwsh -File tools/v2/operacion/verificar-respaldo.ps1 [-Carpeta <respaldo>] [-Dir D:\Operaciones\BarberIA]
param([string]$Dir, [string]$Carpeta, [int]$Puerto = 5433, [string]$Usuario = 'postgres', [string]$ArchivoPgpass)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')
$Dir = Get-DirOperacion $Dir
$bin = $Config.BinPg
if (-not $ArchivoPgpass) { $ArchivoPgpass = Join-Path $Config.Repositorio '.local\pgpass.conf' }
if (-not $Carpeta) {
    $ultima = Get-ChildItem (Join-Path $Dir 'respaldos') -Directory | Where-Object Name -match '^\d{8}-\d{6}$' |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($ultima) { $Carpeta = $ultima.FullName }
}
if (-not $Carpeta -or -not (Test-Path "$Carpeta\manifiesto.json")) { throw 'No hay un respaldo válido que verificar.' }
$nombre = Split-Path $Carpeta -Leaf
if ($nombre -notmatch '^\d{8}-\d{6}$') { throw "Carpeta de respaldo con nombre inesperado: $nombre" }
$base = 'barberia_verificacion_' + ($nombre -replace '-', '_')
$reloj = [Diagnostics.Stopwatch]::StartNew()

foreach ($k in 'PGHOST', 'PGPORT', 'PGUSER', 'PGPASSWORD', 'PGOPTIONS', 'PGSSLMODE', 'PGSSLROOTCERT', 'PGDATABASE') { Remove-Item "Env:$k" -ErrorAction SilentlyContinue }
$env:PGHOST = 'localhost'; $env:PGPORT = "$Puerto"; $env:PGUSER = $Usuario; $env:PGPASSFILE = $ArchivoPgpass

function Invoke-Local([string]$db, [string]$sql) {
    $r = & "$bin\psql.exe" -X -A -t -w -d $db -v ON_ERROR_STOP=1 -c $sql 2>&1
    if ($LASTEXITCODE -ne 0) { throw "psql local falló en $db." }
    return @($r | Where-Object { $_ -ne '' })
}
function Get-FilasSql([string]$archivo) {
    # Cuenta las filas de cada bloque COPY del SQL generado por pg_restore (una fila por línea).
    $filas = @{}; $tabla = $null
    foreach ($l in [IO.File]::ReadLines($archivo)) {
        if ($null -eq $tabla) {
            if ($l -match '^COPY public\.("?)([a-z0-9_]+)\1 ') { $tabla = $Matches[2]; if (-not $filas.ContainsKey($tabla)) { $filas[$tabla] = 0L } }
        } elseif ($l -eq '\.') { $tabla = $null } else { $filas[$tabla]++ }
    }
    return $filas
}

try {
    # 1) Integridad de los archivos frente al manifiesto.
    $manifiesto = Get-Content "$Carpeta\manifiesto.json" -Raw | ConvertFrom-Json
    foreach ($a in $manifiesto.archivos) {
        if ((Get-FileHash "$Carpeta\$($a.archivo)" -Algorithm SHA256).Hash -ne $a.sha256) { throw "SHA-256 distinto en $($a.archivo)." }
    }
    $esperados = [ordered]@{}
    foreach ($linea in Get-Content "$Carpeta\recuentos.tsv") {
        $t, $n = $linea -split "`t"
        if ($t -notmatch '^[a-z0-9_]+$' -or $n -notmatch '^\d+$') { throw "Línea inesperada en recuentos.tsv: $linea" }
        $esperados[$t] = [long]$n
    }
    $datos = @('plataforma.dump') + @(Get-ChildItem $Carpeta -Filter 'negocio-*.dump' | Sort-Object Name | ForEach-Object Name)

    # 2) Restauración a SQL: el esquema se decodifica y se cuentan las filas de cada tabla.
    $tmp = Join-Path ([IO.Path]::GetTempPath()) "barberia-verif-$nombre"
    New-Item -ItemType Directory -Force -Path $tmp | Out-Null
    try {
        & "$bin\pg_restore.exe" --schema-only -f "$tmp\esquema.sql" "$Carpeta\esquema.dump"
        if ($LASTEXITCODE -ne 0) { throw 'pg_restore no pudo decodificar el esquema.' }
        $tablasEsquema = @(Select-String -Path "$tmp\esquema.sql" -Pattern '^CREATE TABLE public\.').Count
        $sumas = @{}
        foreach ($f in $datos) {
            & "$bin\pg_restore.exe" --data-only -f "$tmp\$f.sql" "$Carpeta\$f"
            if ($LASTEXITCODE -ne 0) { throw "pg_restore no pudo decodificar $f." }
            $c = Get-FilasSql "$tmp\$f.sql"
            foreach ($k in $c.Keys) { $sumas[$k] = [long]($sumas[$k] ?? 0) + $c[$k] }
        }
    } finally { Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue }
    $dif = @($esperados.Keys | Where-Object { [long]($sumas[$_] ?? 0) -ne $esperados[$_] } |
        ForEach-Object { "$_ (esperado $($esperados[$_]), en la copia $([long]($sumas[$_] ?? 0)))" })
    if ($tablasEsquema -ne $esperados.Count) { $dif += "tablas en el esquema: $tablasEsquema, esperadas $($esperados.Count)" }
    if ($dif.Count -gt 0) { throw "La copia no coincide con el origen: $($dif -join '; ')" }
    $nivel1 = "restauración a SQL: $($esperados.Count) tablas y $(($esperados.Values | Measure-Object -Sum).Sum) filas coinciden"

    # 3) Restauración completa en una base temporal local, si hay credencial administrativa.
    $nivel2 = $null
    $null = & "$bin\psql.exe" -X -A -t -w -d postgres -c 'select 1' 2>&1
    if ($LASTEXITCODE -ne 0) {
        Write-Registro -Nivel WARN -Evento 'restauracion.base_omitida' -Mensaje 'Sin credencial administrativa local válida (PGPASSFILE): se omite la restauración en base; la verificación por SQL sí se hizo.' -Datos @{ carpeta = $nombre } -Dir $Dir
    } else {
        if (@(Invoke-Local 'postgres' "select count(*) from pg_database where datname='$base'")[0] -ne '0') { throw "La base $base ya existe; no se sobrescribe." }
        Invoke-Local 'postgres' "create database $base" | Out-Null
        # Orden válido sin superusuario (doc 36 §6): tablas, datos y al final índices, restricciones y
        # claves foráneas, que se validan al crearse.
        & "$bin\pg_restore.exe" -w -d $base --section=pre-data --no-owner --no-privileges --exit-on-error "$Carpeta\esquema.dump"
        if ($LASTEXITCODE -ne 0) { throw 'La restauración del esquema (pre-data) falló.' }
        foreach ($f in $datos) {
            $env:PGOPTIONS = if ($f -match '^negocio-(\d+)\.dump$') { "-c app.negocio_id=$($Matches[1])" } else { '' }
            & "$bin\pg_restore.exe" -w -d $base --data-only --no-owner --exit-on-error "$Carpeta\$f"
            if ($LASTEXITCODE -ne 0) { throw "La restauración de $f falló." }
        }
        $env:PGOPTIONS = ''
        & "$bin\pg_restore.exe" -w -d $base --section=post-data --no-owner --no-privileges --exit-on-error "$Carpeta\esquema.dump"
        if ($LASTEXITCODE -ne 0) { throw 'La restauración del esquema (post-data: índices, restricciones y claves foráneas) falló.' }
        $dif = @($esperados.Keys | Where-Object { [long]@(Invoke-Local $base "select count(*) from public.""$_""")[0] -ne $esperados[$_] })
        if ($dif.Count -gt 0) { throw "Diferencias tras restaurar en base: $($dif -join ', ')" }
        Invoke-Local 'postgres' "drop database $base" | Out-Null
        $nivel2 = 'restauración en base temporal correcta (eliminada)'
    }
    $seg = [math]::Round($reloj.Elapsed.TotalSeconds, 1)
    $texto = (@($nivel1, $nivel2) | Where-Object { $_ }) -join '; '
    "verificado {0}: {1}; {2} s" -f (Get-HoraLima), $texto, $seg | Set-Content "$Carpeta\verificacion.txt" -Encoding utf8
    Write-Registro -Nivel INFO -Evento 'restauracion.ok' -Mensaje "Respaldo $nombre verificado: $texto ($seg s)." -Datos @{ carpeta = $nombre; segundos = $seg } -Dir $Dir
    exit 0
} catch {
    Write-Registro -Nivel ERROR -Evento 'restauracion.fallo' -Mensaje "$($_.Exception.Message) Si llegó a crearse, la base $base se conserva para diagnóstico." -Datos @{ carpeta = $nombre } -Dir $Dir
    exit 1
}
