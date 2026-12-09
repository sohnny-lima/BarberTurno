# 36 · Plan de monitoreo y mantenimiento de BarberIA (Proyecto Final)

**Fecha:** 08/12/2026 · **Estado:** vigente · **Decisiones:** V2-DA-174, V2-DA-175 · **Evidencia:** [`pruebas/v2-proy/README.md`](pruebas/v2-proy/README.md)

Este documento es el **plan de monitoreo y mantenimiento** de la versión publicada (`c936eb7`, Azure App Service `barberturno-web-202610` + PostgreSQL Flexible `pg-barberturno-202610`, base `barberturno_v2_demo`). Reúne en un solo lugar lo que antes estaba repartido entre `docs/despliegue.md`, `docs/p-03-alojamiento.md` §12 y `docs/pruebas/recuperacion.md`, y añade la operación programada de `tools/v2/operacion/`.

Principio: **sin coste adicional**. Se usan las métricas de plataforma de Azure Monitor (gratuitas), UptimeRobot (plan gratuito), el *Health check* de App Service, las copias automáticas incluidas en PostgreSQL Flexible y el Programador de tareas de Windows del equipo del responsable. No se activan Application Insights ni Log Analytics (cobran por ingesta, `p-03` §9).

## 1. Objetivos y responsables
| Objetivo | Indicador | Meta | Responsable |
|---|---|---|---|
| Disponibilidad (RNF-02) | % de comprobaciones UP en el mes (UptimeRobot y `vigilar-salud.ps1`) | ≥ 99 % mensual | Responsable del proyecto |
| Rendimiento | Tiempo medio de respuesta ponderado (24 h) | < 1,5 s | Responsable |
| Errores | Tasa de respuestas 5xx (24 h) | < 1 % | Responsable |
| Capacidad de la base | CPU, memoria, almacenamiento y conexiones de PostgreSQL | Por debajo de los umbrales de §4 | Responsable |
| Recuperación (RNF-09) | Antigüedad de la última copia verificada | RPO ≤ 24 h (PITR) y ≤ 7 días (copia lógica); RTO ≤ 4 h | Responsable |

## 2. Registros (logs) estructurados
- **Aplicación:** Spring Boot 4.1 con `logging.structured.format.console: ecs` en el perfil `prod` (`backend/src/main/resources/application-prod.yml`). Cada línea es un JSON **Elastic Common Schema**: `@timestamp`, `log.level`, `log.logger`, `process.thread.name`, `service.name`, `service.version` y `message`.
- **Niveles:** `ERROR` (fallo que requiere acción: excepciones no controladas, saneadas), `WARN` (situación anómala recuperable: integración no configurada, conexión del pool invalidada, intento de acceso rechazado), `INFO` (ciclo de vida y operaciones relevantes: arranque, alta del administrador inicial), `DEBUG` (solo en `dev`). Hibernate silenciado donde duplica errores ya tratados (`org.hibernate.orm.jdbc.error: OFF`).
- **Privacidad:** nunca se registran contraseñas, JWT, cookies ni correos completos; se registran identificadores (`id=…`) y eventos (AGENTS §8). Las respuestas de error al cliente no llevan trazas (`server.error.*`).
- **Retención en producción (V2-DA-175, 08/12/2026):** el registro del contenedor en el sistema de archivos de App Service (`az webapp log config --docker-container-logging filesystem`, límite 100 MB) conserva la salida estándar de la aplicación; se consulta con `az webapp log tail` o `az webapp log download`. Sin coste.
- **Operación:** los scripts de `tools/v2/operacion/` escriben su propio registro JSON por línea con los mismos campos ECS (`log.level`, `event.action`, `message`, `labels.*`) en `D:\Operaciones\BarberIA\registros\operacion-AAAA-MM.jsonl`.

## 3. Herramientas de monitoreo
| Herramienta | Qué vigila | Frecuencia | Alerta | Coste |
|---|---|---|---|---|
| Spring Boot Actuator `/actuator/health` | Salud de la aplicación y de la base (`{"status":"UP"}`, 503 si DOWN); sin detalles expuestos | Bajo demanda | — | 0 |
| *Health check* de App Service | Usa `/actuator/health`; Azure reinicia o retira la instancia no sana | 1 min (plataforma) | Estado del recurso | 0 |
| UptimeRobot `804331244` | Disponibilidad y tiempo de respuesta HTTPS de `/actuator/health` desde el exterior | 5 min | Correo | 0 (plan gratuito) |
| Azure Monitor (métricas de plataforma) | App: peticiones, 4xx, 5xx, tiempo de respuesta, CPU, memoria. PostgreSQL: CPU, memoria, almacenamiento, conexiones | 1 min (retención 93 días) | Evaluación diaria de `metricas-azure.ps1` | 0 |
| `vigilar-salud.ps1` (tarea `\BarberIA\Salud`) | Salud y latencia desde el equipo del responsable; confirma caídas (2 seguidas) y mide su duración | 15 min | `ERROR` en el registro y código de salida 1 en el Programador de tareas | 0 |
| `metricas-azure.ps1` (tarea `\BarberIA\Metricas`) | Métricas clave de las últimas 24 h y umbrales de §4; histórico en `metricas/resumen.csv` | Diaria, 07:00 | `WARN`/`ERROR` en el registro; código 2 si hay un umbral crítico | 0 |
| Alertas del registro de actividad de Azure | Cambios en recursos y *Service Health* | Por evento | Correo | 0 |

## 4. Métricas clave y umbrales
Alineadas con el sistema: una SPA + API en un plan B1 (1 núcleo, 1,75 GB) y PostgreSQL B1ms (2 GB, 50 conexiones). Base de referencia: los 30 días del 08/11 al 08/12/2026.

| Métrica | Fuente | Aviso (`WARN`) | Crítico (`ERROR`) | Referencia 30 días |
|---|---|---|---|---|
| Disponibilidad de `/actuator/health` | UptimeRobot, `vigilar-salud.ps1` | 1 comprobación sin UP | 2 seguidas (caída confirmada) | — |
| Latencia de `/actuator/health` | `vigilar-salud.ps1` | > 3 000 ms, o una comprobación sin respuesta en 20 s (3 intentos) | Segunda comprobación seguida sin UP | ~0,8 s |
| Tasa de 5xx | Azure Monitor `Http5xx/Requests` | ≥ 1 % | ≥ 5 % | 0,45 % (106 de 23 794) |
| Tiempo medio de respuesta ponderado | `HttpResponseTime` | ≥ 1,5 s | ≥ 3 s | 1,54 s (por los días de despliegue) |
| Peor hora (media horaria) | `HttpResponseTime` | ≥ 5 s | ≥ 15 s | 210 s (arranque en un despliegue) |
| Memoria de la app (máx.) | `MemoryWorkingSet` | ≥ 1 200 MB | ≥ 1 500 MB | 442 MB |
| CPU de PostgreSQL (peor hora) | `cpu_percent` | ≥ 80 % | ≥ 95 % | 32 % |
| Memoria de PostgreSQL (máx.) | `memory_percent` | ≥ 95 % | ≥ 98 % | 95 % |
| Almacenamiento de PostgreSQL | `storage_percent` | ≥ 80 % | ≥ 90 % | 13 % |
| Conexiones activas (máx.) | `active_connections` | ≥ 40 | ≥ 47 | 31 |
| Métricas de negocio | Reportes RF-14 por barbería (reservas por estado, cancelaciones, no asistió) | — | — | 0 barberías activas al cierre |

**Observaciones levantadas con el monitoreo (08/12/2026):**
1. Los picos de tiempo de respuesta y de 5xx se concentran en los días de despliegue (11/11, 18–19/11 y 30/11: el arranque del jar tarda ~2,5 min en B1). **Acción:** se mantiene el despliegue en dos fases con ventana anunciada y verificación posterior (`docs/v2/35`), y las ventanas se registran como mantenimiento para el cálculo de RNF-02.
2. El umbral inicial de memoria de PostgreSQL (90 %) avisaba casi a diario: la caché de PostgreSQL mantiene la memoria alta sin que sea un problema. **Acción:** umbral ajustado a 95/98 %.
3. El 04/12/2026 la aplicación se reinició (arranque en 146 s) y a las 12:33 el pool registró `WARN Failed to validate connection` (conexión cerrada por el servidor). Hikari la descartó y siguió funcionando. **Acción:** vigilar la frecuencia con la tarea de salud; si se repite, ajustar `maxLifetime` por debajo del cierre de inactividad del servidor.
4. Hasta el 08/12 la salida de la aplicación no se conservaba en App Service. **Acción:** V2-DA-175.
5. La primera ejecución de `vigilar-salud.ps1` marcó `CUERPO_INVALIDO`: Actuator responde `application/vnd.spring-boot.actuator.v3+json` y PowerShell lo entrega como bytes. **Acción:** corregido en el script; la fila queda en el CSV como evidencia.

## 5. Mantenimiento automatizado
### 5.1 Tareas programadas de la aplicación (`@Scheduled`, dentro del jar)
`ConfiguracionProgramador` habilita `@EnableScheduling` salvo en el perfil `restauracion`. Activas en producción (los indicadores `BARBERTURNO_*_HABILITADO` de App Service desactivan las de WhatsApp de salida y el procesador):
| Tarea | Clase | Frecuencia | Qué hace |
|---|---|---|---|
| Purga de retención de conversaciones | `ProgramadorRetencionWhatsApp.ejecutar` | 1 h | Aplica los plazos de retención por fases (V2-11) |
| Abandono de turnos de IA vencidos | `ProgramadorRetencionWhatsApp.abandonarTurnosIA` | 30 s | Cierra textos temporales de IA sin esperar a la purga |
| Devolución de conversaciones inactivas | `ProgramadorRetornoWhatsApp` | 5 min | Devuelve al asistente las conversaciones humanas inactivas |
| Trabajador de turnos de IA | `ProgramadorTurnosIA` | 1 s | Procesa turnos pendientes (sin clave de IA, no hay turnos) |
| Procesador de eventos y salida de WhatsApp | `ProgramadorEventosWhatsApp`, `ProgramadorSalidaWhatsApp` | 1,5 s / 2 s | **Desactivados en producción** (sin Meta) |

### 5.2 Tareas programadas del sistema (Programador de tareas de Windows = cron)
Instalación: `pwsh -File tools/v2/operacion/instalar-tareas.ps1` (carpeta `\BarberIA\`, usuario actual, sin privilegios de administrador ni contraseñas guardadas; `-Mostrar` lista estado, última ejecución, resultado y próxima; `-Desinstalar` las retira). Equivalencia cron:
```cron
*/15 * * * *  pwsh -File tools/v2/operacion/vigilar-salud.ps1        # Salud
0 7 * * *     pwsh -File tools/v2/operacion/metricas-azure.ps1       # Metricas
0 3 * * 0     pwsh -File tools/v2/operacion/respaldo-produccion.ps1  # Respaldo (+ verificación + retención)
```
Ajustes: `StartWhenAvailable` (si el equipo estaba apagado, se ejecuta al volver), sin instancias simultáneas, límite de tiempo, solo con red; se ejecutan sin ventana (`conhost --headless`). Datos y registros fuera del repositorio en `D:\Operaciones\BarberIA\` (`BT_OPERACION_DIR` o `-Dir` para cambiarlo).

### 5.3 Copias de seguridad
| Copia | Cómo | Frecuencia y retención | Verificación |
|---|---|---|---|
| **Automática de Azure** (principal) | PostgreSQL Flexible, copias completas + WAL con restauración a un instante (PITR) | Continua, 7 días (ampliable a 35 sin coste) | Restauración PITR a un servidor nuevo: procedimiento en `p-03` §12.6 (no ensayado en Azure; crea un recurso) |
| **Lógica programada** (segunda ubicación) | `respaldo-produccion.ps1`: regla temporal del cortafuegos para la IP actual → recuentos → `pg_dump -Fc` del esquema, de los datos de plataforma y de cada barbería (RLS forzada: `app.negocio_id`) → recuentos otra vez (deben coincidir) → manifiesto con SHA-256 → retirada comprobada de la regla (en `finally`, con reintentos; si no se puede comprobar, `ERROR`) | Semanal (domingo 03:00) y bajo demanda; retención 8 semanas | `verificar-respaldo.ps1` al terminar: SHA-256, restauración a SQL con recuento exacto por tabla y, si hay credencial administrativa local, restauración completa en una base temporal |
| Exportación por barbería | Función de plataforma SAAS-P3 (JSON por negocio, restauración aislada) | Bajo demanda | Pruebas `docs/v2/pruebas/v2-saas` |

Seguridad de la copia lógica: la regla del cortafuegos admite solo la IP pública del equipo y dura lo que el volcado (~3 min); si el proceso se corta de golpe (apagado, límite del Programador), la regla queda abierta como mucho hasta la evaluación diaria de las 07:00 (`metricas-azure.ps1` la retira si no hay ningún respaldo en curso y lo registra con `WARN`) o hasta el siguiente respaldo, que también la detecta, y el bloqueo huérfano se retira con aviso (PID inexistente o más de 2 h); conexión TLS `verify-full` con la raíz de Azure; contraseña del rol leída de `.local/` (fuera de Git) solo en el entorno del proceso; bloqueo contra ejecuciones simultáneas; un fallo renombra la carpeta a `-FALLIDO`; la retención (1 a 520 semanas, nunca la copia recién creada) solo se ejecuta tras una verificación correcta y se omite con `-SinVerificar`; la carpeta de operación se resuelve a ruta canónica y debe quedar fuera del repositorio. Consistencia: cada `pg_dump` es una transacción; la comparación de recuentos detecta altas y bajas durante la copia, no modificaciones, por eso se ejecuta de madrugada (la copia consistente a un instante la da el PITR). Todas las tablas con RLS tienen `negocio_id NOT NULL` y sus políticas de lectura filtran solo por negocio, por lo que la suma de las copias por negocio cubre todas sus filas.

### 5.4 Scripts de mantenimiento
| Script | Función |
|---|---|
| `tools/v2/operacion/comun.ps1` | Configuración, registro JSON con niveles, retención de archivos |
| `tools/v2/operacion/vigilar-salud.ps1` | Salud y latencia; confirmación de caídas y duración |
| `tools/v2/operacion/metricas-azure.ps1` | Métricas clave y umbrales; retención de 180/365 días de métricas y registros |
| `tools/v2/operacion/respaldo-produccion.ps1` | Copia lógica de producción, retención de 8 semanas |
| `tools/v2/operacion/verificar-respaldo.ps1` | Verificación de restauración (SQL y base temporal) |
| `tools/v2/operacion/instalar-tareas.ps1` | Instala, muestra o retira las tareas programadas |
| `tools/v2/operacion/panel-monitoreo.ps1` | Panel HTML local: salud, métricas diarias de 30 días, tareas, respaldos y eventos |
| `tools/respaldo.sh`, `tools/restaurar.sh`, `tools/verificar-respaldo.sh` | Respaldo y restauración de la V1 (T-36; 33/33 pruebas) para un servidor Linux con cron (`docs/pruebas/recuperacion.md`) |
| `tools/v2/limpiar-demo.sql`, `tools/v2/revertir-v123.sql` | Limpieza de datos de demostración y reversión de la migración V123 |

## 6. Procedimientos
1. **Revisión diaria (5 min):** `instalar-tareas.ps1 -Mostrar` (resultado 0 en las tres tareas); últimas líneas `WARN`/`ERROR` del registro: `Get-Content D:\Operaciones\BarberIA\registros\operacion-AAAA-MM.jsonl | ConvertFrom-Json | ? 'log.level' -ne 'INFO'`; correo de UptimeRobot.
2. **Ante una caída confirmada:** comprobar `/actuator/health` y el estado del recurso (`az webapp show … --query state`); revisar los registros (`az webapp log tail -g rg-barberturno-prod -n barberturno-web-202610`); reiniciar la app (`az webapp restart`) si el arranque quedó colgado; si sigue fallando tras un despliegue, aplicar la reversión del despliegue (`docs/v2/35` §5). Anotar inicio, fin y causa.
3. **Ante un umbral crítico de métricas:** identificar la hora en `metricas/metricas-*.json` y en Azure Monitor; si coincide con un despliegue, registrarlo como mantenimiento; si no, revisar los registros de esa hora.
4. **Restauración:** (a) error lógico reciente → PITR a un servidor nuevo (`p-03` §12.6), comparar recuentos y cambiar `BT_DB_URL`; (b) pérdida del servidor o de la región → crear una base vacía con `azure.extensions = BTREE_GIST` y, con el rol propietario (sin superusuario): `pg_restore --section=pre-data --no-owner --no-privileges esquema.dump` (tablas); `pg_restore --data-only plataforma.dump`; para cada negocio, `PGOPTIONS="-c app.negocio_id=N" pg_restore --data-only negocio-N.dump` (la política RLS admite las filas de ese negocio); y `pg_restore --section=post-data --no-owner --no-privileges esquema.dump` (índices, restricciones y claves foráneas, que se validan al crearse). Comparar con `recuentos.tsv`. `verificar-respaldo.ps1` sigue este mismo orden en local.
5. **Mensual:** calcular la disponibilidad del mes (§1), revisar `metricas/resumen.csv`, confirmar que hay 4 copias semanales verificadas y ensayar una restauración completa.
6. **Despliegue:** respaldo previo, ventana anunciada, verificación posterior y vuelta atrás (procedimiento de `docs/v2/35` y `docs/despliegue.md`).

## 7. Limitaciones declaradas
- Las tareas del sistema corren en el equipo del responsable: si está apagado, se ejecutan al encenderlo (`StartWhenAvailable`); la vigilancia continua la cubren UptimeRobot y el *Health check* de Azure.
- La restauración completa en base local requiere la credencial administrativa del PostgreSQL local (`.local/pgpass.conf`); el 08/12/2026 no era válida y la verificación quedó en el nivel de SQL (recuento exacto por tabla).
- La restauración PITR en Azure no se ha ensayado (crea un servidor temporal).
- RNF-02 (99 % mensual) sigue **en observación**; no se declara cumplido sin un mes completo de datos.
- **Observación de seguridad pendiente del responsable (08/12/2026):** el cortafuegos de PostgreSQL conserva una regla permanente `ClientIPAddress_2026-10-19_0-1-6` para la IP pública del equipo del responsable, creada desde el portal en octubre. El respaldo ya no la necesita (usa la regla temporal `respaldo-programado`). Se recomienda retirarla (`az postgres flexible-server firewall-rule delete -g rg-barberturno-prod -s pg-barberturno-202610 -n ClientIPAddress_2026-10-19_0-1-6`) y abrir reglas temporales solo cuando haga falta un acceso manual.

## 8. Decisiones
- **V2-DA-174 (08/12/2026):** operación programada sin coste con scripts PowerShell versionados (`tools/v2/operacion/`) y el Programador de tareas de Windows: salud cada 15 min, métricas diarias de Azure Monitor con umbrales y respaldo lógico semanal verificado, como segunda ubicación de las copias automáticas de Azure. Motivo: el criterio de mantenimiento exige automatización y copias programadas verificables, y el alojamiento (App Service B1) no ofrece cron propio para `pg_dump`. Alternativas descartadas: Application Insights/Log Analytics (coste por ingesta) y una VM o contenedor con cron (coste y mantenimiento).
- **V2-DA-175 (08/12/2026):** activar el registro del contenedor en el sistema de archivos de App Service para conservar los registros ECS de la aplicación (sin coste, límite 100 MB). Motivo: sin él, la salida de la aplicación no se podía consultar después de producirse.
