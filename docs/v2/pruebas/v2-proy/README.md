# V2-PROY · Evidencia de monitoreo y mantenimiento (Proyecto Final)

ESTADO: FINAL (08/12/2026, 20:35 Lima); ampliado con la conciliación mensual el 09/12/2026 (encargo 200, V2-DA-176). Capturas de pantalla completa en `capturas/`.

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

## 8. Disponibilidad de noviembre

**09/12/2026, 03:36:34 Lima (08:36:34 UTC).** Consulta real de solo lectura con la sesión existente de Azure CLI; no se modificó Azure. Informe completo: [`disponibilidad-2026-11.json`](disponibilidad-2026-11.json). Plan y decisión: doc 36 §§3–8, **V2-DA-176**. Rama `tarea/V2-PROY-disponibilidad`, desde `b4f767e8ebc5a88f080abc06e745aac70316a12a`.

```powershell
pwsh -NoProfile -File tools/v2/operacion/disponibilidad-mensual.ps1 -Mes 2026-11 -Dir D:\Operaciones\BarberIA
# INFO disponibilidad.mensual: 2026-11: peor caso 99.78595679 %, RNF-02 99.965215402 %
# codigo_script=0
```

El script comprueba los códigos de salida de `az account show`, `az webapp show` y `az monitor metrics list`. Consulta ejecutada: `HealthCheckStatus`, `--interval PT5M --aggregation Average Count`, **2026-11-01T05:00:00Z / 2026-12-01T05:00:00Z** (mes civil completo de Lima, extremo final exclusivo). Se recibieron los **8 640 puntos esperados**: **8 627 correctos, 3 con media 0 y 10 sin muestra**. PT1M no es válido para esta métrica y no se usó.

| Concepto | Minutos | Detalle |
|---|---:|---|
| Mes | 43 200 | 30 días en Lima |
| Sin muestra | 50 | 7 intervalos el 11/11 y 3 el 12/11; se cuentan como caída completa |
| Media 0 | 15 | 18/11, 02:35–02:50 Lima; Count 4, 5 y 5 |
| Caída de la métrica | 65 | 50 + 15 |
| Caídas registradas (unión) | 42,466667 | 18/11: 29 min; 30/11: 13 min 28 s |
| Caída registrada adicional | 27,466667 | Se añaden 14 min del 18/11 y 13 min 28 s del 30/11; sin duplicar los 15 min de Azure |
| **Caída de peor caso** | **92,466667 (92 min 28 s)** | **99,785956790 %** sobre 43 200 min, sin excluir mantenimiento |
| Mantenimiento (unión) | 77,466667 (77 min 28 s) | 35 + 29 + 13 min 28 s |
| Denominador RNF-02 | 43 122,533333 | 43 200 − 77,466667 |
| **Caída fuera de mantenimiento** | **15** | **RNF-02 = 99,965215402 %**, INFO, código **0** |

Fórmulas: peor caso = `100 × (1 − 92,466666… / 43200)`; RNF-02 = `100 × (1 − 15 / (43200 − 77,466666…))`. Se calcula sin redondeos intermedios; los minutos del JSON se redondean a seis decimales y los porcentajes a nueve. El umbral se compara antes de redondear.

Ventanas en [`../../operacion/ventanas-mantenimiento.json`](../../operacion/ventanas-mantenimiento.json), SHA-256 `B34D34657ADCAD8E4ACB63A1539D3DF41723B1D4E4898D4FCE95DC193E279AC6`:

- **11/11 14:35–15:10 Lima (35 min): estimada desde la métrica.** Se buscó la hora en `docs/v2/`, sus evidencias y la plantilla del informe V2. Solo se encontró la referencia a la publicación (doc 36 §4, esta evidencia §2 y doc 21 §8.4), sin hora exacta. Se usa el tramo de siete intervalos sin muestra como autoriza el encargo.
- **18/11 02:23–02:52 Lima (≈29 min):** [`../../21-v2-consolidacion.md`](../../21-v2-consolidacion.md) §8.4. También se registra la caída: la plataforma solo refleja 15 min. Es una precisión conservadora del encargo; no se añaden dos veces sus minutos.
- **30/11 17:46:47–18:00:15 Lima (13 min 28 s):** [`../v2-ux2/README.md`](../v2-ux2/README.md) §4. Mantenimiento de publicación y caída registrada por separado; Azure la presenta como correcta.
- **12/11 08:45–08:50 y 09:10–09:20 Lima:** sin muestra, sin fuente de mantenimiento ni causa demostrada; los 15 min permanecen como caída fuera de mantenimiento.

**Límites:** medición de plataforma cada 5 min, prorrateo uniforme dentro de un intervalo, sin muestra = caída, ventana del 11/11 estimada, límites del 18/11 aproximados y caída del 30/11 tomada del registro; **UptimeRobot no consultado**. Las exclusiones reconstruyen publicaciones documentadas, no prueban que se anunciara la ventana. El resultado supera 99 % con el método declarado, pero no sustituye una comprobación externa continua. Retención de métricas de Azure: 93 días; conservar el informe mensual.

### Verificación del encargo 200

Implementación: `729c2a87c2faee080a6998f5faafef71b6f7b7e2` (scripts, ventanas y estado inicial). Commits de evidencia y cierre en el registro del encargo 200 de `docs/tareas.md`; sin merge por instrucción.

Entorno comprobado: PowerShell **7.6.11**, Azure CLI **2.92.0**, Git **2.45.1.windows.1**. Sin cambios en Java; Javadoc añadido: ninguno. No se ejecutan Maven, frontend ni PostgreSQL: el alcance solo afecta operación y documentación.

| Comando o comprobación | Resultado |
|---|---|
| Parser PowerShell (`Parser.ParseFile`) de los tres scripts afectados | 0 errores |
| `pwsh -NoProfile -File tools/v2/operacion/probar-disponibilidad.ps1` | **92 comprobaciones correctas, código 0**, sin red ni tareas instaladas/modificadas |
| `-Simular` (incluido en la regresión) | **26 comprobaciones por mes**, en noviembre 2026, febrero bisiesto 2028 y diciembre 2026; 30, 29 y 31 días |
| Casos del núcleo | Correcto/50 %/0 %, Average nulo, Count cero/ausente, punto ausente, serie vacía, UTC equivalente y fin exclusivo; uniones, solapes y recortes; fórmulas y seis límites de nivel/salida; rechazo de fechas sin desfase, medias inválidas, duplicados, marcas fuera de PT5M, ventanas inválidas y denominador nulo |
| Fallos de CLI y parámetros (simulados, esperados) | Mes inválido o futuro, fallo de `az monitor` y sesión inválida → ERROR/2; el fallo de consulta no guarda un informe de éxito |
| Definición de tarea mensual | XML aceptado por `Schedule.Service.NewTask(0).XmlText`; disparador tipo 4, día 1, todos los meses (4095), 07:30, sesión interactiva limitada, red, batería, `IgnoreNew`, `StartWhenAvailable`, 10 min y acción sin `-Mes` fijo. Todos los cmdlets del Programador sustituidos: **sin instalación real** |
| Consulta real `-Mes 2026-11` | **INFO/0**, cifras anteriores; JSON en `D:\Operaciones\BarberIA\disponibilidad\disponibilidad-2026-11.json`; evento ECS en el registro mensual externo; copia del JSON en esta carpeta |
| `git diff --check` y codificación | Sin errores; UTF-8 sin BOM, LF en documentación/JSON y CRLF en `.ps1` |

La regresión imprime cuatro errores esperados para comprobar las salidas de fallo:

```text
ERROR disponibilidad.fallo: Excepción al llamar a "ParseExact" con "3" argumentos: "The DateTime represented by the string '2026-13-01T00:00:00-05:00' is not supported in calendar 'System.Globalization.GregorianCalendar'."
ERROR disponibilidad.fallo: Solo se concilian meses completos ya terminados en Lima.
ERROR disponibilidad.fallo: Azure Monitor no respondió a la consulta HealthCheckStatus (PT5M).
ERROR disponibilidad.fallo: La CLI de Azure no tiene sesión (ejecute «az login»).
92 comprobaciones correctas; ninguna consulta de red ni tarea instalada/modificada.
```

Los eventos `tareas.instalada` de esa regresión están en su carpeta temporal de pruebas: son llamadas al registro desde el instalador con `Register-ScheduledTask` sustituido, no instalaciones reales.

Incidencias de herramientas previas al resultado final (resueltas, sin cambios de permisos ni configuración):

```text
fatal: Unable to create 'D:/Proyectos/BarberTurno/.git/index.lock': Permission denied
ERROR: [Errno 13] Permission denied: [ruta de registro .azure/commands omitida]
ERROR: argument --query: invalid jmespath_type value: 'azure-cli'
No se puede recuperar la variable "$script:capturadas" porque no se ha establecido.
```

Git y la consulta real se repitieron con escalada aprobada; la versión de Azure se obtuvo con `az version -o json`. La primera prueba exploratoria del instalador falló por alcance de la variable del capturador; el arnés versionado usa una variable explícita del proceso y pasó la regresión. Una lectura del JSON exploratorio desde el TEMP del sandbox no encontró el archivo creado en el TEMP del proceso escalado: el informe final se ejecutó en la ruta de operación explícita y se copió al repositorio. Hubo además búsquedas `rg` con rutas inexistentes/comodines de Windows y un parche sin coincidencia de contexto en README; se corrigieron las búsquedas y el contexto, sin cambios parciales en archivos protegidos.

**Cierre:** sin push ni merge; integración e instalación reservadas al coordinador. No se accedió a `.local/coordinacion/` ni se cargaron valores de `.local/`; sin cambios en Azure, backend, frontend, entregables, APF2, requisitos, arquitectura, AGENTS o CLAUDE. Sin nuevos servicios, etiquetas, ACL, remotos, worktrees ni procesos persistentes. Los tres ZIP inicialmente sin seguimiento en `entregables/proyecto-final/` se conservaron intactos. **NO PUDE COMPROBAR:** UptimeRobot, la hora exacta del 11/11, el anuncio previo de ventanas ni una ejecución mensual real del Programador (no instalada por instrucción).

## 9. Restauración completa y seguridad operativa (09/12/2026)

| Comprobación | Resultado |
|---|---|
| Restauración completa del respaldo `20261208-205012` en una base nueva del PostgreSQL 18 local (`verificar-respaldo.ps1`, credencial administrativa restablecida) | `restauracion.ok`: 29 tablas y 47 filas coinciden con los recuentos de producción; 9,7 s; base temporal eliminada |
| Tarea `\BarberIA\Disponibilidad` instalada y lanzada con `Start-ScheduledTask` | Resultado 0; `disponibilidad-2026-11.json` generado; próxima ejecución 01/01/2027 07:30 |
| Guarda de las herramientas de la demo (V2-DA-177) | `validar-local.ps1` 49/49 (tras la revisión g185 de Gemini: 5 hallazgos corregidos); comprobación real de solo lectura contra `barberturno-web-202610`: **RECHAZADA** (producción usa la base y los roles de la demo) |
| Cortafuegos de `pg-barberturno-202610` | 57 reglas: 13 `app-*` necesarias; 44 sobrantes (1 manual de octubre y 43 `demo-v2-*` de la demo detenida). Retiradas por el responsable el 09/12/2026 09:06 (44 de 44, con respaldo JSON previo); quedan 13 `app-*`, salud `UP`; segunda ejecución: 0 sobrantes |
| Ensayo PITR en servidor temporal (V2-DA-178) | Ejecutado por el responsable: restauraciones en 7,3, 7,3 y 8,3 min (`Ready`, PostgreSQL 18, base `barberturno_v2_demo` presente). La tercera, con clave restablecida solo en el temporal: `Comprobación SQL (flyway|tablas|negocios): 123|29|0`, total 12,6 min, temporal borrado. Tras cada ensayo solo queda `pg-barberturno-202610`. Las dos primeras no completaron el SQL (error del guion y clave de `btadmin` no vigente) |
