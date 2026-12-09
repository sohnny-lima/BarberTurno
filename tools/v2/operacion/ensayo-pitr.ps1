# Ensayo de restauración a un instante (PITR) de la base de producción en un servidor TEMPORAL,
# con verificación SQL y borrado (V2-DA-178). No modifica el servidor de producción.
# Coste: céntimos (Standard_B1ms + 32 GB durante ~15 min). Requiere `az login` y PostgreSQL 18 (psql).
# Uso:
#   pwsh -File ensayo-pitr.ps1 -Simular          # muestra los pasos, sin red
#   pwsh -File ensayo-pitr.ps1                   # restaura a hace 2 h, verifica con az y SQL, y borra
#   pwsh -File ensayo-pitr.ps1 -Conservar        # no borra el temporal (bórrelo luego a mano)
# La clave del administrador se restablece con una aleatoria SOLO en el servidor temporal, como en
# una recuperación real en la que no se disponga de ella; nunca se escribe en disco ni en el registro.
param([switch]$Simular, [switch]$Conservar, [ValidateRange(1, 160)][int]$HorasAtras = 2, [string]$Dir)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'comun.ps1')

$g = $script:Config.GrupoRecursos; $origen = $script:Config.Servidor; $base = $script:Config.Base
$temp = 'pg-bt-pitr-' + (Get-Date -Format yyyyMMddHHmm)
$instante = [DateTime]::UtcNow.AddHours(-$HorasAtras).ToString('yyyy-MM-ddTHH:mm:ssZ')
# Guarda: solo se borra un servidor con el nombre del ensayo, nunca el de origen.
if ($temp -notmatch '^pg-bt-pitr-\d{12}$' -or $temp -ieq $origen) { throw 'Nombre de servidor temporal no válido.' }

if ($Simular) {
    Write-Output "SIMULAR: restaurar $origen al instante $instante (UTC) en $temp ($g)."
    Write-Output "SIMULAR: comprobar estado, versión y que exista la base $base."
    Write-Output 'SIMULAR: abrir una regla para la IP del equipo y restablecer la clave de btadmin SOLO en el temporal.'
    Write-Output "SIMULAR: consultar versión de Flyway, número de tablas y de negocios en $base."
    Write-Output "SIMULAR: borrar $temp$(if ($Conservar) { ' (omitido por -Conservar)' })."
    exit 0
}

$Dir = Get-DirOperacion $Dir
Assert-SesionAzure
$t0 = Get-Date
$codigo = 0
Write-Registro INFO pitr.inicio "Restaurando $origen al instante $instante (UTC) en $temp" @{ temporal = $temp } -Dir $Dir
try {
    az postgres flexible-server restore -g $g -n $temp --source-server $origen --restore-time $instante -o none
    if ($LASTEXITCODE -ne 0) { throw 'Falló la restauración.' }
    $min = [math]::Round(((Get-Date) - $t0).TotalMinutes, 1)
    $s = az postgres flexible-server show -g $g -n $temp -o json | ConvertFrom-Json
    Write-Registro INFO pitr.restaurado "Restaurado en $min min: estado $($s.state), versión $($s.version)" @{ minutos = $min } -Dir $Dir
    $dbs = @(az postgres flexible-server db list -g $g -s $temp --query '[].name' -o tsv)
    if ($dbs -notcontains $base) { throw "Falta la base $base en el servidor restaurado." }

    $ip = (Invoke-RestMethod -Uri 'https://api.ipify.org' -TimeoutSec 20).Trim()
    if ($ip -notmatch '^\d{1,3}(\.\d{1,3}){3}$') { throw 'No se pudo obtener la IP pública del equipo.' }
    az postgres flexible-server firewall-rule create -g $g -s $temp -n ensayo-pitr --start-ip-address $ip --end-ip-address $ip -o none
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo abrir el cortafuegos del servidor temporal.' }
    $clave = 'Ens-' + [guid]::NewGuid().ToString('N') + '!Aa1'
    az postgres flexible-server update -g $g -n $temp --admin-password $clave -o none
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo restablecer la clave del administrador en el servidor temporal.' }
    Start-Sleep 20   # la regla del cortafuegos tarda unos segundos en aplicarse
    $sql = "select (select max(version) from flyway_schema_history where success)||'|'||(select count(*) from information_schema.tables where table_schema='public')||'|'||(select count(*) from negocio)"
    $env:PGPASSWORD = $clave; $env:PGSSLMODE = 'require'; $env:PGCONNECT_TIMEOUT = '30'
    try {
        $r = & (Join-Path $script:Config.BinPg 'psql.exe') -X -A -t -h "$temp.postgres.database.azure.com" -U btadmin -d $base -c $sql 2>$null
        if ($LASTEXITCODE -ne 0) { throw 'La consulta SQL al servidor temporal falló.' }
    } finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue; $clave = $null }
    Write-Registro INFO pitr.sql "Comprobación SQL (flyway|tablas|negocios): $(([string]$r).Trim())" -Dir $Dir
} catch {
    $codigo = 1
    Write-Registro ERROR pitr.fallo $_.Exception.Message -Dir $Dir
} finally {
    if ($Conservar) {
        Write-Registro WARN pitr.conservado "Servidor $temp conservado: bórrelo con az postgres flexible-server delete -g $g -n $temp --yes" -Dir $Dir
    } else {
        $existe = az postgres flexible-server list -g $g --query "[?name=='$temp'].name" -o tsv
        if ($existe) {
            az postgres flexible-server delete -g $g -n $temp --yes -o none
            if ($LASTEXITCODE -ne 0) { $codigo = 1; Write-Registro ERROR pitr.borrado "No se pudo borrar $temp; bórrelo a mano" -Dir $Dir }
            else { Write-Registro INFO pitr.borrado "Servidor temporal $temp borrado" -Dir $Dir }
        }
    }
    Write-Registro INFO pitr.fin "Duración total: $([math]::Round(((Get-Date) - $t0).TotalMinutes, 1)) min" @{ codigo = $codigo } -Dir $Dir
}
exit $codigo
