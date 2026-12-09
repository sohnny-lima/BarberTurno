# Guion de sustentación de BarberIA

Proyecto Final AC-S18-PROY · Integrador I: Sistemas Software · 08/12/2026.
Duración prevista **12:00**. Demostración **3:30** (diapositivas 13–14, 07:55–11:25). Las notas de las 16 diapositivas contienen la explicación y sus fuentes. Los tiempos son una guía de ensayo.

## Preparación previa

1. Revisar las limitaciones y la evidencia V2-PROY con `ESTADO: FINAL` del 08/12, 20:35 Lima. Distinguir copia verificada a SQL, restauración completa en base no realizada y PITR Azure sin ensayo. No improvisar cumplimiento de RNF-02.
2. Preparar exclusivamente el entorno local V2 con datos ficticios. Seguir README del repositorio; no arrancar durante verify u otra suite PostgreSQL. Abrir el navegador a 390 px o tamaño móvil y otra ventana de personal a escritorio.
3. Dejar iniciadas las sesiones del cliente y del personal antes de compartir pantalla. Usar solo cuentas `@ejemplo.test`; introducir las claves fuera de la vista del público. No abrir variables del servidor, archivos privados ni consola de configuración.
4. Comprobar catálogo, horarios y una franja futura libre. La demo dev/demo depende de su reloj: no seleccionar una cita pasada ni prometer la misma fecha de una captura histórica. No cambie el reloj de Windows.
5. Tener PDF y PPTX abiertos como respaldo. Las capturas del cierre son locales con Elegant/Kusi ficticias. No se presentan como capturas de un negocio real.
6. Para producción, limitarse a la portada pública o al health en lectura. **No crear cuentas, barberías, reservas ni pagos en producción durante esta defensa.**

## Secuencia con tiempos

| Diapositiva | Intervalo | Tema |
|---|---|---|
| 1 | 00:00–00:20 | BarberIA |
| 2 | 00:20–00:50 | Problema y evolución |
| 3 | 00:50–01:20 | Alcance real del producto |
| 4 | 01:20–01:55 | Arquitectura y buenas prácticas |
| 5 | 01:55–02:30 | Datos y concurrencia |
| 6 | 02:30–03:15 | Pruebas de software |
| 7 | 03:15–04:05 | Seguridad y observaciones corregidas |
| 8 | 04:05–04:50 | Despliegue con Maven y reversión |
| 9 | 04:50–05:45 | Monitoreo de la aplicación |
| 10 | 05:45–06:20 | Métricas y respuesta a incidentes |
| 11 | 06:20–07:15 | Mantenimiento automatizado |
| 12 | 07:15–07:55 | Backups y recuperación |
| 13 | 07:55–08:05 | Demostración local |
| 14 | 08:05–11:25 | Reserva y gestión de una cita |
| 15 | 11:25–11:40 | Autoría y límites |
| 16 | 11:40–12:00 | Cierre y preguntas |

## Ideas que debe explicar en cada bloque

**00:00–02:30, contexto, alcance y arquitectura (1–5).**
«BarberIA concentra las citas en una disponibilidad única. El APF2 fue diseño; el APF3, una barbería con Excel; la V2 publicada comparte la tecnología entre negocios sin compartir sus datos. Angular presenta, Java decide y PostgreSQL refuerza la integridad. Una cuenta global puede tener papeles locales distintos. El sistema publicado no tiene aún barberías reales activadas.»

**02:30–04:50, pruebas, seguridad y despliegue (6–8).**
Explicar diferencias entre unidad, integración y E2E. Presentar 4372/4372 antes de C-3, 74/74 focales después, 899/899 frontend, 136/136 E2E y 91 capturas del jar definitivo. «Una sesión válida no elimina CSRF. Probamos tanto token ausente como erróneo y papeles no autorizados. Dos defectos de integridad se corrigieron con validaciones y cerrojos.» Explicar el jar Maven, el respaldo y el cambio de archivo verificado por SHA-256. No llamar despliegue continuo a un workflow que solo verifica.

**04:50–07:55, monitoreo y mantenimiento (9–12).**
«Los logs prod usan JSON ECS. INFO describe un evento relevante y WARN una condición controlada anómala. Health no revela componentes. UptimeRobot consulta cada cinco minutos. Azure Monitor registró 23 794 peticiones, 0,45 % 5xx y media ponderada de 1,541 s en 30 días. El plan tiene umbrales y acciones. Tres tareas Windows terminaron con 0, y Salud se ejecutó sola a las 20:30. Requieren equipo, sesión iniciada y red. El respaldo de 29 tablas/47 filas se verificó a SQL; falta restaurarlo por completo en una base.» Diferenciar @Scheduled, cron de Linux y Programador de Windows. Explicar que una copia requiere restauración comprobada, que RPO mide pérdida máxima de datos y RTO tiempo de recuperación. PITR configurado y restauración por negocio local son evidencias distintas.

Los intervalos exactos de cada diapositiva prevalecen sobre estas agrupaciones si se necesita ajustar el ensayo.

## Demostración paso a paso de 3 minutos 30 segundos

| Tiempo desde 07:55 | Acción local | Qué decir o comprobar |
|---|---|---|
| 00:00–00:10 | Mostrar diapositiva 13 y pasar al navegador | «Usaré datos ficticios locales; las claves ya se introdujeron fuera de pantalla.» |
| 00:10–00:55 | Como cliente, entrar a la barbería, elegir servicio, profesional y día/hora disponible | El catálogo pertenece a esa barbería. Java calcula franjas con horarios, bloqueos y reservas vigentes. |
| 00:55–01:20 | Leer el resumen y confirmar | Señalar fecha/hora Lima, servicio, duración, precio y profesional. Ver la cita y su estado en Mis citas. |
| 01:20–02:10 | Pasar a la ventana del personal del mismo negocio y abrir la cita en Agenda | La misma reserva existe en servidor. El barbero solo atiende sus asignadas. Nota para el equipo invisible al cliente. No cambiar roles por consola. |
| 02:10–02:55 | Consultar Reportes con rango que incluya la cita y descargar Excel | Los filtros se conservan y las agrupaciones concilian. POI escribe el archivo; Commons Lang y Guava tienen usos concretos. No prometer ingresos cobrados: son conteos de reservas. |
| 02:55–03:30 | Abrir Ayuda y volver al PPTX | Mostrar asistencia por pantalla y explicar que permisos y concurrencia los impone Java. Reafirmar integraciones inactivas y piloto pendiente. |

Si aparece un conflicto de franja, leer el error y consultar otra hora: es un rechazo esperado ante una disponibilidad que cambió. No debilitar reglas para continuar la demostración. Si el entorno no responde en 15 segundos, pasar a las capturas de la diapositiva 14 y declarar: «Muestro evidencia del build definitivo, no una ejecución en vivo». El recorrido conserva su tiempo. La alternativa de producción es solo de lectura y no sustituye crear una reserva local.

**11:25–12:00, autoría, límites y cierre (15–16).**
«La medición del 8 de diciembre da 40,79 % Java de producto y 56,87 % con pruebas. Declaro el apoyo de asistentes de IA; mi responsabilidad es comprender y defender las decisiones. Faltan CP-11, aceptación, piloto y ensayo de recuperación completa/PITR. Puedo mostrar dónde se aplica cada regla y cómo se comprueba.»

## Preguntas de defensa con respuestas basadas en el código

Las rutas Java siguientes parten de `backend/src/main/java/pe/barberturno/`; las pruebas parten de `backend/src/test/java/pe/barberturno/`.

| Pregunta | Respuesta y dónde comprobarla |
|---|---|
| ¿Dónde vive la regla de una reserva? | En `reservations/ReservaService.java:ReservaService.crear`, que consulta reglas, bloquea, valida y guarda. Angular recibe permisos; no autoriza ni decide disponibilidad. |
| ¿Qué sucede con dos clientes que confirman la misma hora? | Se serializa el acceso al profesional bajo el protocolo y se revalida. `ConcurrenciaReservaIT` prueba carreras. `V1__esquema_inicial.sql` y V100/V102 conservan EXCLUDE como red de integridad. Una confirmación incompatible se rechaza. |
| ¿Por qué bloquear primero al cliente? | La ficha limita reservas activas y solapes del mismo cliente. Después se toman barberos en orden estable. Véase `ReservaService` y arquitectura §8. Invertir orden abre carreras o interbloqueos. |
| ¿Cómo evita una filtración al reutilizar conexiones? | `common/tenancy/DialectoNegocio.java:beginTransaction` fija `set_config('app.negocio_id', ?, true)` en la conexión transaccional. El valor local termina con la transacción. Las políticas RLS no dependen de un filtro de interfaz. |
| ¿El administrador de plataforma puede leer toda la agenda? | Su función global no lo convierte en personal del negocio. Las rutas/servicios exigen el papel local y el ámbito RLS; las operaciones excepcionales autorizadas, como exportación, tienen controles propios. Véanse `docs/v2/05-roles-permisos.md` y `platform/`. |
| ¿Por qué CSRF si el servidor usa JWT? | El navegador envía automáticamente la cookie de sesión. `common/security/SecurityConfig.java` usa DEFAULT_CSRF_MATCHER. `auth/AuthCsrfHttpIT` y `billing/SuscripcionCsrfIT` comprueban ausencia/token erróneo con sesión. Un JWT en cookie no elimina el riesgo. |
| ¿Cómo distingue probar rol y probar CSRF? | Probar un rol con CSRF válido para llegar a autorización. Probar sin token y con token incorrecto con sesión válida para aislar CSRF. Un mismo 403 no demuestra ambas defensas. |
| ¿Qué observa en los logs y qué nunca registra? | `application-prod.yml` activa ECS; `reporting/ReporteExcelService.java` registra actor, filas, bytes y duración a INFO, invariante fallida a WARN. No contraseñas, cookies, JWT, cuerpos completos ni correos completos. El informe además cita un WARN real de Hikari del 04/12, abreviado de la evidencia ECS. |
| ¿Qué significa health UP? | `/actuator/health` ofrece estado sin detalles; el perfil común/prod limita exposición a health. Sirve para detectar salud general, no para certificar reservas correctas, rendimiento o disponibilidad mensual por sí solo. Véanse `application.yml` y `application-prod.yml`. |
| ¿Cómo mide 99 % mensual? | Conciliar incidentes y ventanas de mantenimiento en Lima y aplicar la fórmula de P-03 §12.7. Un panel móvil de 30 días y un correo de prueba no demuestran el mes natural. RNF-02 sigue en observación. |
| ¿Qué métricas de rendimiento tiene? | T-43 registra p95 de disponibilidad 11 ms con 50 usuarios/300 s en V1 local, commit 1af9640. No se extrapola a Azure V2. La evidencia FINAL añade métricas reales 08/11–08/12: media 1,541 s, 0,45 % 5xx, memoria app 442 MB y conexiones máximas 31. Son medias/recursos de Azure, no p95 ni prueba de carga con negocios reales. |
| ¿Qué diferencia hay entre @Scheduled y cron? | `ProgramadorEventosWhatsApp` y los otros programadores viven dentro del proceso Java. Cron o Programador Windows dispara un proceso independiente con identidad, directorio, horario y política de fallos. Una anotación o receta no prueba que se ejecutó en producción. |
| ¿Qué tareas están activas? | El código define tareas condicionales; el cierre documenta procesadores externos desactivados. `ProgramadorRetencionWhatsApp` depende de retencion.habilitada. La evidencia FINAL acredita retención, abandono, retorno y trabajador IA activos, sin turnos sin clave, y tres tareas Windows instaladas/ejecutadas con 0. Entrada/salida WhatsApp apagadas. No afirmar conversaciones reales a partir del trabajador activo. |
| ¿Qué hace un backup funcional? | Crear una copia consistente y verificable, protegerla, revisar su frescura y restaurarla en un destino separado. `tools/respaldo.sh` y `restaurar.sh` comprueban salida y conteos; los scripts V2 respaldo-produccion.ps1 y verificar-respaldo.ps1 tienen evidencia FINAL: copia, hash y restauración a SQL con 29 tablas/47 filas. La restauración completa en base se omitió por credencial local inválida. No ejecutar scripts V1 sobre producción V2 por analogía. |
| ¿RPO y RTO son lo mismo? | RPO 24 h limita la pérdida de datos tolerada; RTO 4 h limita el tiempo de recuperación. El ensayo local V1 de 56 filas no prueba el RTO de Azure. Véase `docs/pruebas/recuperacion.md`. |
| ¿Ha restaurado PITR en Azure? | No hay evidencia disponible al corte. PITR de 7 días está configurado, pero no se declara ensayado. `platform/respaldo/RestauracionNegocioIT` prueba restauración lógica aislada local; es otro mecanismo. |
| ¿Cómo despliega y revierte? | `backend/pom.xml` perfil con-frontend produce el jar único. El doc 35 registra respaldo, subida/hash, ensayo, parada/copia/arranque y verificación. En c936eb7 no cambió el esquema: basta el jar anterior verificado; una migración requiere plan específico. |
| ¿Qué corrigió la revisión de cierre? | `platform/InvitacionService.java` verifica suscripción antes de aceptar/registrar (ca3b394). `billing/SuscripcionService.java` toma cerrojo 141414 y rechaza plan con cupo insuficiente (b1dbcf3). Buscar las clases por nombre si cambia su subcarpeta. `InvitacionSuscripcionIT` y `SuscripcionCupoIT` prueban bordes y carreras. |
| ¿Para qué usa las librerías exigidas? | `ReporteExcelService`: POI crea XLSX; Commons Lang detecta prefijos y POI aplica quotePrefixed; Guava comprueba que conteos sumen y mide duración; SLF4J/Logback registra el evento. No son dependencias decorativas. |
| ¿Cómo demuestra la autoría con asistentes? | Declarar su uso, explicar una decisión y reproducir su prueba. Seguir `ReservaController → ReservaService → ReservaRepository → EXCLUDE`, interpretar un rechazo y justificar el procedimiento de recuperación. No afirmar haber escrito manualmente todo ni presentar las notas como certificación de dominio. |

## Fuentes de las cifras

- Backend 4372 y focal 74: `docs/pruebas/v2-cierre-196.md` y doc 35 §§3–4; b1dbcf3/ca3b394 y bb9e62e.
- Frontend 899, E2E 136 y capturas 91: `docs/v2/pruebas/v2-cierre/README.md` y JSON del cierre; 4eb58ea integrado en c936eb7.
- Publicación y 27 comprobaciones: doc 35 §5, c936eb7.
- Carga V1: `docs/pruebas/carga/carga-t-43.json`, 1af9640. Recuperación V1: `docs/pruebas/recuperacion.md`, cierre 68d5b5a.
- Java: `fuentes/generadores/medicion-java.txt`, HEAD 6337dce, 08/12/2026, Node 24.21.0.
- Monitoreo/mantenimiento: doc 36 y evidencia V2-PROY **ESTADO: FINAL**, 08/12 20:35 Lima, aplicación c936eb7. Operación a002be5: 720 h de métricas, tres tareas con resultado 0, copia 29 tablas/47 filas (189,3 s) y SQL (0,3 s). PITR y restauración completa en base pendientes.
