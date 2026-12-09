# V2-PROY · Evidencia de monitoreo y mantenimiento (Proyecto Final)

ESTADO: FINAL (08/12/2026, 20:35 Lima). Capturas de pantalla completa en `capturas/` (se añaden en la misma rama).

Plan y procedimientos: [`../../36-monitoreo-mantenimiento.md`](../../36-monitoreo-mantenimiento.md). Scripts: `tools/v2/operacion/`. Producción: `c936eb7` (Flyway 123, 0 barberías). Las horas son de Lima (UTC−5); los registros JSON usan UTC.

## 1. Registros estructurados de producción (ECS)
Obtenidos con `az webapp log tail -g rg-barberturno-prod -n barberturno-web-202610` el 08/12/2026, después de activar el registro del contenedor (V2-DA-175). Muestra completa en [`registros-produccion-ecs.jsonl`](registros-produccion-ecs.jsonl) (9 líneas, sin datos personales). Extracto:
```json
{"@timestamp":"2026-12-04T08:05:27.666243343Z","log":{"level":"INFO","logger":"pe.barberturno.BarberTurnoApplication"},"process":{"pid":69,"thread":{"name":"main"}},"service":{"name":"barberturno","version":"0.0.1-SNAPSHOT"},"message":"Started BarberTurnoApplication in 146.322 seconds …"}
{"@timestamp":"2026-12-04T12:33:19.673479691Z","log":{"level":"WARN","logger":"com.zaxxer.hikari.pool.PoolBase"},"process":{"pid":69,"thread":{"name":"HikariPool-1:housekeeper"}},"service":{"name":"barberturno"},"message":"HikariPool-1 - Failed to validate connection … (This connection has been closed.) …"}
```
Niveles observados: `INFO` (arranque, Tomcat, Actuator expone 1 endpoint, alta del administrador inicial `id=1`) y `WARN` (WhatsApp sin configurar, conexión del pool invalidada).

## 2. Métricas de Azure Monitor (30 días)
`pwsh -File tools/v2/operacion/metricas-azure.ps1 -Horas 720` (08/11 → 08/12/2026):

| Métrica | Valor | Evaluación |
|---|---|---|
| Peticiones | 23 794 | — |
| Errores 5xx / 4xx | 106 / 499 | tasa 5xx 0,45 % (OK) |
| Tiempo medio ponderado | 1,541 s | `WARN` (≥ 1,5 s) |
| Peor hora (media horaria) | 210,35 s | `ERROR`: arranque durante un despliegue |
| Memoria máx. de la app | 442 MB | OK |
| PostgreSQL CPU media / peor hora | 11,09 % / 32,49 % | OK |
| PostgreSQL memoria máx. | 95,17 % | `WARN` con el umbral inicial de 90 % → umbral ajustado (doc 36 §4, obs. 2) |
| PostgreSQL almacenamiento | 13,27 % | OK |
| Conexiones activas máx. | 31 | OK |

Días con peor tiempo medio diario: 11/11 (6,59 s), 19/11 (3,20 s) y 30/11 (3,19 s); los 5xx se concentran el 11/11, 18/11 y 30/11. Todos son días de publicación (V2 el 11/11, consolidación 18–19/11, UX 30/11).

Ejecución de 24 h (tarea programada, 08/12 20:24): 765 peticiones, 0 % de 5xx, tiempo medio 0,015 s, CPU media de PostgreSQL 10,62 %, memoria máx. 91,96 % → `WARN` con el umbral antiguo.

## 3. Salud cada 15 minutos
`salud/salud-2026-12.csv` (extracto):
```
fecha_utc,fecha_lima,http,estado,ms,intentos
2026-12-09T01:10:56Z,2026-12-08 20:10:56,200,CUERPO_INVALIDO,586,3   ← defecto del script (doc 36 §4, obs. 5), corregido
2026-12-09T01:11:40Z,2026-12-08 20:11:40,200,UP,810,1
2026-12-09T01:24:39Z,2026-12-08 20:24:39,200,UP,799,1               ← primera ejecución desde el Programador de tareas
2026-12-09T01:30:01Z,2026-12-08 20:30:01,200,UP,813,1               ← ejecución automática a la hora programada
```

## 4. Tareas programadas
`pwsh -File tools/v2/operacion/instalar-tareas.ps1 -Mostrar` (08/12/2026, 20:31):
```
Tarea    Estado UltimaEjecucion    Resultado Proxima
Metricas  Ready 8/12/2026 20:24:37         0 9/12/2026 07:00:00
Respaldo  Ready 8/12/2026 20:25:33         0 13/12/2026 03:00:00
Salud     Ready 8/12/2026 20:30:00         0 8/12/2026 20:45:00
```
Las tres se lanzaron desde el Programador de tareas (`Start-ScheduledTask`) y terminaron con resultado 0; `Salud` se ejecutó además sola a las 20:30.

## 5. Respaldo lógico programado y verificación
Ejecución lanzada por la tarea `\BarberIA\Respaldo` (08/12/2026 20:25–20:29):
```
INFO  respaldo.cortafuegos | Regla temporal «respaldo-programado» abierta para la IP pública actual.
INFO  respaldo.ok          | Respaldo 20261208-202534 válido: 29 tablas, 47 filas, 0 negocios, Flyway 123, 189.3 s.
INFO  respaldo.cortafuegos | Regla temporal «respaldo-programado» retirada.
WARN  restauracion.base_omitida | Sin credencial administrativa local válida (PGPASSFILE): se omite la restauración en base; la verificación por SQL sí se hizo.
INFO  restauracion.ok      | Respaldo 20261208-202534 verificado: restauración a SQL: 29 tablas y 47 filas coinciden (0.3 s).
```
Manifiesto: `esquema.dump` 174 154 B (SHA-256 `75E64FED…8DEA9`), `plataforma.dump` 9 223 B (SHA-256 `00E0FEEE…07A27`), 16 tablas con RLS. No hay `negocio-N.dump` porque producción tiene 0 barberías; el camino por negocio está implementado igual que en el respaldo del cierre (`app.negocio_id` + `--enable-row-security`), pero esta ejecución no lo recorrió. Tras la ejecución, la lista de reglas del cortafuegos ya no contiene `respaldo-programado`.

Incidencias de la puesta en marcha (registradas, no ocultas):
1. Primer intento (20:12): fallo de PowerShell al tratar una lista de un solo elemento (`Count`); carpeta renombrada a `20261208-201257-FALLIDO`, regla retirada. Corregido.
2. Segundo intento (20:18): copia válida (188,4 s); la verificación falló porque la credencial administrativa local ya no es válida. Se añadió la verificación por SQL, que no necesita base (doc 36 §7).

Copias automáticas de Azure: `az postgres flexible-server list` → retención 7 días, geo-redundancia desactivada, restauración más antigua posible 2026-12-02 05:37 UTC.

## 6. Tareas `@Scheduled` activas en producción
Indicadores de App Service: `BARBERTURNO_IA_HABILITADA=false`, `BARBERTURNO_WHATSAPP_PROCESADOR_HABILITADO=false`, `BARBERTURNO_WHATSAPP_SALIDA_HABILITADO=false`. Quedan activas la purga de retención (1 h), el abandono de turnos de IA (30 s), la devolución de conversaciones inactivas (5 min) y el trabajador de turnos de IA (1 s, sin trabajo sin clave). Detalle en doc 36 §5.1.

## 7. Revisión independiente y correcciones (08/12/2026, 20:45–20:55)
Revisión de solo lectura de Gemini sobre `a002be5`: 8 hallazgos. Validación del coordinador y resultado:

| # | Hallazgo | Validación | Corrección |
|---|---|---|---|
| 1 | La retirada de la regla del cortafuegos no comprobaba el código de salida de `az`; un corte abrupto dejaba regla y bloqueo huérfanos | Válido | Retirada con 3 reintentos y comprobación explícita (si no se puede comprobar: `ERROR` y código 1); aviso de regla residual al empezar; bloqueo con PID y retirada de bloqueos huérfanos |
| 2 | `estado.json` guardaba la fecha en ISO y `ConvertFrom-Json` la convierte a `[DateTime]` según la cultura | Válido | Se guarda en segundos Unix; un estado ilegible se reinicia |
| 3 | (a) filas RLS con `negocio_id` nulo o políticas compartidas; (b) consistencia entre volcados; (c) una conexión por tabla | (a) No aplica: todas las tablas RLS tienen `negocio_id NOT NULL` y sus políticas de lectura filtran solo por negocio. (b) Válido como limitación. (c) Válido | (b) documentado en doc 36 §5.3 (el PITR da la copia consistente); (c) recuentos con una sola consulta por contexto |
| 4 | Nombres de base y de tabla interpolados sin validar; carpeta vacía | Válido | Validación por expresión regular y control de carpeta vacía |
| 5 | Procedimiento de restauración con `--disable-triggers` imposible sin superusuario en Azure | Válido | Procedimiento por secciones (pre-data → datos con `app.negocio_id` → post-data) en doc 36 §6 y en `verificar-respaldo.ps1` |
| 6 | Series de métricas emparejadas por índice | Válido | Emparejadas por marca de tiempo y protegidas si vienen vacías |
| 7 | `panel-monitoreo.ps1` frágil con series de un punto | Válido | Arreglos forzados y códigos de salida de `az` comprobados |
| 8 | Retención antes de verificar; textos del doc 36 | Válido | La retención solo corre tras una verificación correcta (y no sigue enlaces); textos alineados |

Repetición tras las correcciones (20:50–20:55): `vigilar-salud.ps1` UP en 692 ms; `metricas-azure.ps1 -Horas 24` con evaluación `INFO`; `respaldo-produccion.ps1` → copia `20261208-205012` válida (29 tablas, 47 filas) y «Regla temporal «respaldo-programado» retirada (comprobado)»; `verificar-respaldo.ps1` → 29 tablas y 47 filas coinciden; `panel-monitoreo.ps1` generado. Durante la corrección, una edición automática dañó `verificar-respaldo.ps1` y la primera verificación de esa copia falló (la retención no se ejecutó, como debía); el script se reescribió y la verificación posterior fue correcta.


Segunda revisión independiente (Copilot, solo lectura, sobre `e5014d1`): confirma corregidos los hallazgos 2 y 4 a 7 de Gemini y aporta 4 nuevos, todos válidos y corregidos:

| # | Hallazgo | Corrección |
|---|---|---|
| C1 | Si el proceso se corta de golpe, la regla temporal del cortafuegos queda abierta hasta el siguiente respaldo (una semana) | `metricas-azure.ps1` (diario, 07:00) retira la regla `respaldo-programado` residual si no hay ningún respaldo en curso y lo registra con `WARN` |
| C2 | `-SinVerificar` no omitía la retención y `-RetencionSemanas 0` podía borrar la copia recién creada | Retención validada (1–520 semanas), omitida con `-SinVerificar` y sin tocar nunca la copia recién creada |
| C3 | La comprobación «fuera del repositorio» comparaba cadenas sin canonicalizar (`-Dir` relativo o con `..`) | Ruta canónica resuelta antes de comparar (probado: `.\x\..\y` dentro del repositorio se rechaza) |
| C4 | Un `estado.json` incompleto (`{"desde":null}`) fallaba con StrictMode | Se validan ambos campos y el estado se reinicia (probado) |