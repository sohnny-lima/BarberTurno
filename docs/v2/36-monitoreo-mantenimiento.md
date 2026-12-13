# 36 · Plan de monitoreo y mantenimiento de BarberIA (Proyecto Final)

**Fecha:** 09/12/2026 · **Estado:** vigente · **Decisiones:** V2-DA-174…176 · **Evidencia:** [`pruebas/v2-proy/README.md`](pruebas/v2-proy/README.md)

Este documento es el **plan de monitoreo y mantenimiento** de la versión publicada (`70f8a1b` desde el 13/12/2026; antes, `c936eb7`; Azure App Service `barberturno-web-202610` + PostgreSQL Flexible `pg-barberturno-202610`, base `barberturno_v2_demo`). Reúne en un solo lugar lo que antes estaba repartido entre `docs/despliegue.md`, `docs/p-03-alojamiento.md` §12 y `docs/pruebas/recuperacion.md`, y añade la operación programada de `tools/v2/operacion/`.

Principio: **sin coste adicional**. Se usan las métricas de plataforma de Azure Monitor (gratuitas), UptimeRobot (plan gratuito), el *Health check* de App Service, las copias automáticas incluidas en PostgreSQL Flexible y el Programador de tareas de Windows del equipo del responsable. No se activan Application Insights ni Log Analytics (cobran por ingesta, `p-03` §9).

## 1. Objetivos y responsables
| Objetivo | Indicador | Meta | Responsable |
|---|---|---|---|
| Disponibilidad (RNF-02) | Conciliación mensual de `HealthCheckStatus` y caídas registradas, excluido mantenimiento (§6); contraste externo con UptimeRobot y `vigilar-salud.ps1` | ≥ 99 % mensual | Responsable del proyecto |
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
| `disponibilidad-mensual.ps1` (tarea `\BarberIA\Disponibilidad`, instalada el 09/12/2026, resultado 0) | Concilia el mes civil anterior en Lima con `HealthCheckStatus` (PT5M, Average y Count), mantenimiento y caídas documentadas; JSON en `disponibilidad/` | Día 1, 07:30 | Evento ECS `disponibilidad.mensual`: INFO/0 ≥ 99 %, WARN/1 < 99 %, ERROR/2 < 98 % de RNF-02 | 0 |
| Alertas del registro de actividad de Azure | Cambios en recursos y *Service Health* | Por evento | Correo | 0 |

## 4. Métricas clave y umbrales
Alineadas con el sistema: una SPA + API en un plan B1 (1 núcleo, 1,75 GB) y PostgreSQL B1ms (2 GB, 50 conexiones). Base de referencia: los 30 días del 08/11 al 08/12/2026.

| Métrica | Fuente | Aviso (`WARN`) | Crítico (`ERROR`) | Referencia 30 días |
|---|---|---|---|---|
| Disponibilidad de `/actuator/health` | UptimeRobot, `vigilar-salud.ps1` | 1 comprobación sin UP | 2 seguidas (caída confirmada) | — |
| Disponibilidad mensual RNF-02 | `disponibilidad-mensual.ps1` (métrica de plataforma + registros; §6) | < 99 % | < 98 % | Noviembre: 99,965215402 %; peor caso 99,785956790 % (mes civil completo, no la referencia móvil de 30 días) |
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
30 7 1 * *    pwsh -File tools/v2/operacion/disponibilidad-mensual.ps1 # Disponibilidad (mes anterior)
0 3 * * 0     pwsh -File tools/v2/operacion/respaldo-produccion.ps1  # Respaldo (+ verificación + retención)
```
Ajustes: `StartWhenAvailable` (si el equipo estaba apagado, se ejecuta al volver), sin instancias simultáneas, límite de tiempo, solo con red; se ejecutan sin ventana (`conhost --headless`). Datos y registros fuera del repositorio en `D:\Operaciones\BarberIA\` (`BT_OPERACION_DIR` o `-Dir` para cambiarlo).

`Disponibilidad` usa un disparador mensual nativo (XML del Programador, todos los meses, día 1, 07:30 hora del equipo en Lima), sesión interactiva, permisos limitados y límite de 10 min. **09/12/2026:** instalada con `instalar-tareas.ps1` y ejecutada con `Start-ScheduledTask`, resultado 0 (evidencias §9); próxima ejecución 01/01/2027 07:30. Las tres tareas anteriores no se modificaron. Si el equipo permanece apagado durante varios meses, recuperar cada mes omitido con `-Mes yyyy-MM` antes de los 93 días de retención de Azure Monitor.

### 5.3 Copias de seguridad
| Copia | Cómo | Frecuencia y retención | Verificación |
|---|---|---|---|
| **Automática de Azure** (principal) | PostgreSQL Flexible, copias completas + WAL con restauración a un instante (PITR) | Continua, 7 días (ampliable a 35 sin coste) | Restauración PITR a un servidor nuevo: procedimiento en `p-03` §12.6; **ensayado el 09/12/2026** con `ensayo-pitr.ps1` en un servidor temporal (§7) |
| **Lógica programada** (segunda ubicación) | `respaldo-produccion.ps1`: regla temporal del cortafuegos para la IP actual → recuentos → `pg_dump -Fc` del esquema, de los datos de plataforma y de cada barbería (RLS forzada: `app.negocio_id`) → recuentos otra vez (deben coincidir) → manifiesto con SHA-256 → retirada comprobada de la regla (en `finally`, con reintentos; si no se puede comprobar, `ERROR`) | Semanal (domingo 03:00) y bajo demanda; retención 8 semanas | `verificar-respaldo.ps1` al terminar: SHA-256, restauración a SQL con recuento exacto por tabla y, si hay credencial administrativa local, restauración completa en una base temporal |
| Exportación por barbería | Función de plataforma SAAS-P3 (JSON por negocio, restauración aislada) | Bajo demanda | Pruebas `docs/v2/pruebas/v2-saas` |

Seguridad de la copia lógica: la regla del cortafuegos admite solo la IP pública del equipo y dura lo que el volcado (~3 min); si el proceso se corta de golpe (apagado, límite del Programador), la regla queda abierta como mucho hasta la evaluación diaria de las 07:00 (`metricas-azure.ps1` la retira si no hay ningún respaldo en curso y lo registra con `WARN`) o hasta el siguiente respaldo, que también la detecta, y el bloqueo huérfano se retira con aviso (PID inexistente o más de 2 h); conexión TLS `verify-full` con la raíz de Azure; contraseña del rol leída de `.local/` (fuera de Git) solo en el entorno del proceso; bloqueo contra ejecuciones simultáneas; un fallo renombra la carpeta a `-FALLIDO`; la retención (1 a 520 semanas, nunca la copia recién creada) solo se ejecuta tras una verificación correcta y se omite con `-SinVerificar`; la carpeta de operación se resuelve a ruta canónica y debe quedar fuera del repositorio. Consistencia: cada `pg_dump` es una transacción; la comparación de recuentos detecta altas y bajas durante la copia, no modificaciones, por eso se ejecuta de madrugada (la copia consistente a un instante la da el PITR). Todas las tablas con RLS tienen `negocio_id NOT NULL` y sus políticas de lectura filtran solo por negocio, por lo que la suma de las copias por negocio cubre todas sus filas.

### 5.4 Scripts de mantenimiento
| Script | Función |
|---|---|
| `tools/v2/operacion/comun.ps1` | Configuración, registro JSON con niveles, retención de archivos |
| `tools/v2/operacion/vigilar-salud.ps1` | Salud y latencia; confirmación de caídas y duración |
| `tools/v2/operacion/metricas-azure.ps1` | Métricas clave y umbrales; retención de 180/365 días de métricas y registros |
| `tools/v2/operacion/disponibilidad-mensual.ps1` | Conciliación mensual RNF-02, informe JSON y evento ECS; `-Simular` verifica clasificación y fórmulas sin red |
| `tools/v2/operacion/probar-disponibilidad.ps1` | Regresión sin red: calendarios, simulaciones, fallos de CLI y definición mensual (registro de tareas sustituido) |
| `tools/v2/operacion/respaldo-produccion.ps1` | Copia lógica de producción, retención de 8 semanas |
| `tools/v2/operacion/verificar-respaldo.ps1` | Verificación de restauración (SQL y base temporal) |
| `tools/v2/operacion/instalar-tareas.ps1` | Instala, muestra o retira las tareas programadas |
| `tools/v2/operacion/panel-monitoreo.ps1` | Panel HTML local: salud, métricas diarias de 30 días, tareas, respaldos y eventos |
| `tools/respaldo.sh`, `tools/restaurar.sh`, `tools/verificar-respaldo.sh` | Respaldo y restauración de la V1 (T-36; 33/33 pruebas) para un servidor Linux con cron (`docs/pruebas/recuperacion.md`) |
| `tools/v2/limpiar-demo.sql`, `tools/v2/revertir-v123.sql` | Limpieza de datos de demostración y reversión de la migración V123 |

## 6. Procedimientos
1. **Revisión diaria (5 min):** `instalar-tareas.ps1 -Mostrar` (resultado 0 en las tareas instaladas); últimas líneas `WARN`/`ERROR` del registro: `Get-Content D:\Operaciones\BarberIA\registros\operacion-AAAA-MM.jsonl | ConvertFrom-Json | ? 'log.level' -ne 'INFO'`; correo de UptimeRobot.
2. **Ante una caída confirmada:** comprobar `/actuator/health` y el estado del recurso (`az webapp show … --query state`); revisar los registros (`az webapp log tail -g rg-barberturno-prod -n barberturno-web-202610`); reiniciar la app (`az webapp restart`) si el arranque quedó colgado; si sigue fallando tras un despliegue, aplicar la reversión del despliegue (`docs/v2/35` §5). Anotar inicio, fin y causa.
3. **Ante un umbral crítico de métricas:** identificar la hora en `metricas/metricas-*.json` y en Azure Monitor; si coincide con un despliegue, registrarlo como mantenimiento; si no, revisar los registros de esa hora.
4. **Restauración:** (a) error lógico reciente → PITR a un servidor nuevo (`p-03` §12.6), comparar recuentos y cambiar `BT_DB_URL`; (b) pérdida del servidor o de la región → crear una base vacía con `azure.extensions = BTREE_GIST` y, con el rol propietario (sin superusuario): `pg_restore --section=pre-data --no-owner --no-privileges esquema.dump` (tablas); `pg_restore --data-only plataforma.dump`; para cada negocio, `PGOPTIONS="-c app.negocio_id=N" pg_restore --data-only negocio-N.dump` (la política RLS admite las filas de ese negocio); y `pg_restore --section=post-data --no-owner --no-privileges esquema.dump` (índices, restricciones y claves foráneas, que se validan al crearse). Comparar con `recuentos.tsv`. `verificar-respaldo.ps1` sigue este mismo orden en local.
5. **Mensual:** conciliar RNF-02 con `pwsh -File tools/v2/operacion/disponibilidad-mensual.ps1` (por defecto mes anterior en Lima; `-Mes 2026-11` para repetir noviembre; `-Dir` cambia el destino). Revisar `disponibilidad/disponibilidad-yyyy-MM.json` y el evento ECS `disponibilidad.mensual`; revisar además `metricas/resumen.csv`, confirmar que hay 4 copias semanales verificadas y ensayar una restauración completa.
6. **Despliegue:** respaldo previo, ventana anunciada, verificación posterior y vuelta atrás (procedimiento de `docs/v2/35` y `docs/despliegue.md`).

**Conciliación mensual (V2-DA-176):** se consulta `az monitor metrics list` para `barberturno-web-202610`, métrica `HealthCheckStatus`, `--interval PT5M --aggregation Average Count`, desde el día 1 a las 00:00 Lima hasta el día 1 siguiente (extremo final excluido; noviembre = 01/11 05:00 UTC a 01/12 05:00 UTC). PT1M no es compatible con esta métrica. Se recorre toda la cuadrícula esperada: media 100 con muestras = correcto; media < 100 = degradado o caído, con `(100 − media)/100 × 5` minutos de caída; punto ausente, media nula o Count ausente/cero = sin muestra y 5 min completos de caída.

El registro versionado [`operacion/ventanas-mantenimiento.json`](operacion/ventanas-mantenimiento.json) contiene `inicio`, `fin` (ISO-8601 con desfase), `motivo` y `fuente`; sin `tipo` es mantenimiento; `tipo: "caida-registrada"` añade caídas documentadas no captadas o captadas solo parcialmente. Una caída en una publicación requiere ambas entradas: la entrada de caída no excluye mantenimiento por sí misma. Se recortan al mes y se unen los solapamientos de cada tipo. Dentro de una caída registrada se cuenta caída completa; fuera de ella se usa la proporción de la métrica, uniforme dentro de cada intervalo. Así no se suma dos veces un mismo minuto y se respetan los límites con segundos.

- **Peor caso:** `100 × (1 − caída total / minutos del mes)`, sin descontar mantenimiento. Noviembre: 43 200 min.
- **RNF-02:** `100 × (1 − caída fuera de mantenimiento / (minutos del mes − mantenimiento))`. El nivel se determina con RNF-02 sin redondear: INFO/0 ≥ 99 %, WARN/1 ≥ 98 % y < 99 %, ERROR/2 < 98 %. Un fallo de consulta, datos inválidos o denominador nulo produce `disponibilidad.fallo` ERROR/2, sin sustituir el informe válido anterior.

Para noviembre: ventana del 11/11 14:35–15:10 **estimada desde la métrica** (35 min); consolidación 18/11 02:23–02:52, límites aproximados documentados (29 min); UX2 30/11 17:46:47–18:00:15 (13 min 28 s). La caída registrada del 18/11 completa los 14 min que Azure no refleja; la del 30/11 añade sus 13 min 28 s. Los tres huecos del 12/11 (08:45, 09:10 y 09:15; 15 min) quedan fuera de mantenimiento, sin atribuirles una causa.

## 7. Limitaciones declaradas
- Las tareas del sistema corren en el equipo del responsable: si está apagado, se ejecutan al encenderlo (`StartWhenAvailable`); la vigilancia continua la cubren UptimeRobot y el *Health check* de Azure.
- **Restauración completa en base local (09/12/2026):** con la credencial administrativa local restablecida, `verificar-respaldo.ps1` restauró el respaldo `20261208-205012` en una base nueva del PostgreSQL 18 local en el orden de producción (pre-data, datos de plataforma y de cada negocio, post-data): 29 tablas y 47 filas coinciden, 9,7 s, base temporal eliminada. Desde entonces la verificación semanal incluye los dos niveles (SQL y base).
- **Ensayo PITR en Azure (09/12/2026, V2-DA-178):** tres restauraciones de `pg-barberturno-202610` a un instante de 2 h antes en servidores temporales (`pg-bt-pitr-*`), todas `Ready` en PostgreSQL 18 con la base `barberturno_v2_demo` presente: 7,3, 7,3 y 8,3 min. En la tercera, la comprobación SQL sobre los datos restaurados devolvió **Flyway 123, 29 tablas, 0 negocios**, igual que producción; duración total 12,6 min y servidor temporal borrado. RTO medido ≈ 11 min hasta poder consultar los datos (restauración, regla y clave), muy por debajo de las 4 h de RNF-09. Hallazgo: la clave de `btadmin` disponible para el responsable no era la vigente (la segunda ejecución falló al autenticarse); el procedimiento restablece una clave aleatoria **solo en el servidor restaurado** con `az postgres flexible-server update --admin-password`, que no requiere la anterior. **Resuelto después:** el responsable restableció la clave de `btadmin` en producción el 09/12 a las 23:56 y, de nuevo, el 13/12/2026 a las 04:09 (la vigente); ni la aplicación ni el respaldo usan ese rol, la regla temporal de comprobación se retiró (quedan las 13 `app-*`) y la salud siguió en `UP`. El ensayo no cambia la URL de la app ni toca el servidor de producción.
- **RNF-02, noviembre de 2026:** 99,965215402 % según esta conciliación (15 min de caída fuera de mantenimiento / 43 122,533333 min computables; mantenimiento 77,466667 min). **Peor caso: 99,785956790 %**, con 92,466667 min de caída / 43 200 min. Supera el 99 % bajo el método declarado; no acredita por sí solo disponibilidad externa continua. Límites: métrica de plataforma cada 5 min; sin muestra = caída; ventana del 11/11 estimada desde la métrica; 18/11 aproximado y completado con el registro; caída del 30/11 tomada del registro porque Azure no la recoge; **UptimeRobot no consultado**. Detalle reproducible en [`pruebas/v2-proy/disponibilidad-2026-11.json`](pruebas/v2-proy/disponibilidad-2026-11.json).
- **Observación de seguridad (08/12/2026; resuelta el 09/12):** el cortafuegos de PostgreSQL tiene 57 reglas, de las cuales solo las 13 `app-*` (IP de salida actuales de `barberturno-web-202610`) son necesarias. Sobran 44: la regla manual `ClientIPAddress_2026-10-19_0-1-6` de octubre (el respaldo usa la regla temporal `respaldo-programado`) y las 43 `demo-v2-*` de la app de demostración `barberturno-v2-demo-202611`, detenida desde V2-CONS. Esas IP de Azure son compartidas con otros clientes de la unidad de escalado, así que amplían la superficie de acceso a la base de producción sin uso. Retirada preparada con respaldo JSON previo y comprobación de salud (`.local/operacion-respaldo-cortafuegos/retirar-reglas-sobrantes.ps1`, con `-Simular`); **ejecutada por el responsable el 09/12/2026 a las 09:06:** 44 de 44 reglas retiradas, quedan las 13 `app-*` y la salud de producción siguió en `UP`; una segunda ejecución encontró 0 reglas sobrantes. Respaldo de las 57 reglas en `.local/operacion-respaldo-cortafuegos/reglas-antes-20261209-0906.json` (fuera de Git).
- **Herramientas de la demo y producción (09/12/2026):** desde V2-CONS la app de producción usa la base `barberturno_v2_demo` y los roles `bt_v2_demo`/`bt_v2_demo_app`, que son los nombres fijos de `tools/demo-azure/`. Ejecutar `retirar.ps1 -Confirmar`, `preparar-base.ps1`, `sembrar.ps1` o `configurar-app.ps1` habría actuado sobre producción (borrado de la base, datos ficticios o cambio de claves). Ejecutar `cortafuegos.ps1` habría reabierto las 43 reglas. Se añade una guarda que lo impide (V2-DA-177).

## 8. Decisiones
- **V2-DA-174 (08/12/2026):** operación programada sin coste con scripts PowerShell versionados (`tools/v2/operacion/`) y el Programador de tareas de Windows: salud cada 15 min, métricas diarias de Azure Monitor con umbrales y respaldo lógico semanal verificado, como segunda ubicación de las copias automáticas de Azure. Motivo: el criterio de mantenimiento exige automatización y copias programadas verificables, y el alojamiento (App Service B1) no ofrece cron propio para `pg_dump`. Alternativas descartadas: Application Insights/Log Analytics (coste por ingesta) y una VM o contenedor con cron (coste y mantenimiento).
- **V2-DA-175 (08/12/2026):** activar el registro del contenedor en el sistema de archivos de App Service para conservar los registros ECS de la aplicación (sin coste, límite 100 MB). Motivo: sin él, la salida de la aplicación no se podía consultar después de producirse.
- **V2-DA-176 (09/12/2026, encargo 200):** automatizar la conciliación mensual RNF-02 con `disponibilidad-mensual.ps1`, Azure Monitor `HealthCheckStatus` PT5M (Average/Count) y ventanas versionadas con fuente. Sin muestra cuenta como caída completa; las caídas registradas completan las omisiones de la plataforma; se unen solapamientos y se conservan dos cifras (peor caso y RNF-02 sin mantenimiento). Noviembre incluye el 11/11 estimado desde el hueco de la métrica, el 18/11 documentado y el 30/11 registrado; las exclusiones son retrospectivas, no prueban aviso previo. Tarea mensual día 1 a las 07:30 con las mismas condiciones que las existentes, instalada el 09/12/2026 y ejecutada con resultado 0 (evidencia §9). JSON y ECS fuera del repositorio, copia saneada de noviembre en las evidencias; `-Simular` y regresión sin red. Sin cambios en Azure ni coste adicional. El contraste con el monitor externo queda pendiente; esta decisión no cambia requisitos, API, DDL ni permisos.
- **V2-DA-177 (09/12/2026):** las cinco herramientas de `tools/demo-azure/` que actúan en Azure o en la base (`preparar-base`, `sembrar`, `configurar-app`, `cortafuegos` y `retirar`) comprueban antes de cualquier acción real qué base, usuario de aplicación y usuario de migraciones usa la app de producción (`BT_DB_URL`, `BT_DB_USER` y `BT_FLYWAY_USER`, consultados uno a uno con `--query` para no recibir claves). Abortan si alguno coincide con la demo, sin distinguir mayúsculas. También abortan (falla cerrada) si `az` falla, si devuelve una cantidad de valores distinta de uno o si la URL no tiene la forma `jdbc:postgresql://host/base[?…]`. Las simulaciones siguen sin red. Motivo: tras V2-CONS, producción reutiliza la base y los roles de la demo, y `retirar.ps1 -Confirmar` borraría la base de producción. Validación: `validar-local.ps1`, 49 comprobaciones (16 nuevas con un `az` sintético, incluidas URL malformadas, varios valores, fallo de `az` y aborto real de `preparar-base` y `sembrar` sin `az`). Además, una comprobación real de solo lectura contra producción, que rechaza. Revisión independiente de Gemini (g185): 5 hallazgos, todos corregidos. No cambia requisitos, API, DDL ni Azure.
- **V2-DA-178 (09/12/2026):** versionar el ensayo PITR como `tools/v2/operacion/ensayo-pitr.ps1` (con `-Simular`), ejecutado a demanda por el responsable y no programado, porque crea un recurso de pago (céntimos por ensayo). Restaura a un servidor temporal `pg-bt-pitr-AAAAMMDDHHMMSS` (aborta si ya existe), abre una regla solo para la IP del equipo en ese servidor, restablece allí la clave del administrador con una aleatoria que no se guarda, consulta Flyway, tablas y negocios, y borra el temporal en `finally` con reintentos (solo el que esta ejecución pidió crear y con ese patrón, nunca el de origen); el código de salida es 0 solo si todos los pasos terminan bien. Revisión de Gemini g189: 7 hallazgos (borrado sin comprobar `az list`, colisión de nombre, Ctrl+C registrado como éxito, limpieza de la clave, códigos de salida, `max(version)` textual de Flyway), corregidos y probados con un `az` simulado. Motivo: RNF-09 exige un RTO verificable y la copia consistente a un instante la da el PITR, no la copia lógica. Resultado: §7. No cambia requisitos, API, DDL ni la configuración de producción.
