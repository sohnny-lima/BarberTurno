# Guion de sustentación de BarberIA

Proyecto Final AC-S18-PROY · 08/12/2026. **8 diapositivas, 7:00 como máximo**. Las preguntas de defensa quedan fuera de la exposición cronometrada. No hay demo adicional obligatoria.

## Preparación

- Abra el PPTX y el PDF; revise las notas y las 16 capturas completas, tomadas por el responsable. Identifique aplicación c936eb7, operación b819e54 y capturas 6185148.
- Use las capturas para la exposición. Si el docente pide una demo, muestre una pantalla ya abierta durante un máximo de 15 segundos dentro del bloque de construcción, sustituyendo ese tiempo de explicación. No añada otro bloque.
- Si utiliza local, prepare antes datos ficticios y sesiones. No muestre claves, configuración privada ni respaldos. Producción solo en lectura; no ejecute mantenimiento ni restauraciones durante la defensa.
- Ensaye con cronómetro. Al llegar a 6:30 pase al cierre. Las transiciones están incluidas en cada bloque.

## Secuencia con tiempos

| Diapositiva | Intervalo | Duración | Bloque |
|---|---|---|---|
| 1 | 00:00–00:45 | 00:45 | Problema y solución |
| 2 | 00:45–01:30 | 00:45 | Arquitectura |
| 3 | 01:30–02:30 | 01:00 | Pruebas de software y seguridad |
| 4 | 02:30–03:30 | 01:00 | Despliegue del proyecto |
| 5 | 03:30–04:30 | 01:00 | Monitoreo del proyecto |
| 6 | 04:30–05:30 | 01:00 | Mantenimiento del proyecto |
| 7 | 05:30–06:30 | 01:00 | Construcción del proyecto final |
| 8 | 06:30–07:00 | 00:30 | Cierre |

Total: **0:45 + 0:45 + 5 × 1:00 + 0:30 = 7:00**.

## Texto de apoyo y notas del orador

### 1. Problema y solución (00:00–00:45)

00:00–00:45 (45 s).
Las citas coordinadas por mensajes, llamadas y anotaciones no ofrecen una disponibilidad única y dificultan seguir los cambios. BarberIA permite consultar servicios y profesionales, reservar y administrar la agenda. Nació como BarberTurno para una barbería de Huamanga; el APF3 implementó ese diseño y la V2 lo extendió a varios negocios. Conservo ambos avances en el informe. La aplicación está publicada desde el 2 de diciembre, pero todavía no hay barberías reales incorporadas. Por eso distingo la implementación comprobada de su futura validación con usuarios.
Fuente: Informe, Partes I–II · doc 35, c936eb7.

### 2. Arquitectura (00:45–01:30)

00:45–01:30 (45 s).
Angular presenta la interfaz. Los servicios de Spring Boot sobre Java 21 aplican las reglas y las transacciones. PostgreSQL separa los datos por negocio mediante RLS y refuerza los intervalos con EXCLUDE. Una cuenta tiene identidad global y papeles locales. Para crear una reserva, el servicio bloquea los recursos en orden, revalida la disponibilidad y guarda reserva, auditoría y aviso en una transacción. Los permisos de acción vienen de Java. Maven incorpora interfaz y API en un jar. Esta separación mantiene la lógica de negocio en el servidor.
Fuente: Parte II, arquitectura y concurrencia · c936eb7 / V123.

### 3. Pruebas de software y seguridad (01:30–02:30)

01:30–02:30 (60 s).
La prueba unitaria comprueba una regla aislada; la integración utiliza componentes y PostgreSQL real; el E2E recorre la aplicación en un navegador. El 8 de diciembre, Vitest superó 899 pruebas en 89 archivos. Las ocho clases de seguridad sumaron 105 pruebas sin fallos, errores ni omitidas. Incluyen autenticación, CSRF, cookie, cabeceras, aislamiento y rutas reales. Las comprobaciones públicas fueron once de once. El cierre histórico registra 4372 pruebas backend antes del último ajuste, 74 focales posteriores y 136 E2E; no sumo estas ejecuciones como casos únicos. Una sesión válida se prueba sin CSRF y con token erróneo; el rol se prueba con token válido. No atribuyo un pentest externo a estas pruebas.
Fuente: Capítulo final, Pruebas de software y seguridad · capturas 01–03, 6185148.

### 4. Despliegue del proyecto (02:30–03:30)

02:30–03:30 (60 s).
Maven Wrapper fija la herramienta. El perfil con-frontend compila Angular y lo incorpora al jar de Spring Boot. La captura muestra BUILD SUCCESS y un jar de 138,2 megabytes. Este comando usa skipTests: empaqueta, pero no sustituye verify. La publicación existente utiliza App Service Linux B1 con Java 21 y PostgreSQL Flexible 18, HTTPS, Always On y health. El procedimiento prepara la transferencia mientras el servicio sigue activo, guarda un respaldo y el jar anterior, comprueba SHA-256 y realiza el corte. Después verifica salud y flujos; el cierre registró 27 controles. Como ese cierre no cambió el esquema, la reversión usa el jar anterior. La operación integrada en main no significa que se haya redesplegado la aplicación.
Fuente: Capítulo final, Despliegue del proyecto · capturas 04–05 y navegador, 6185148.

### 5. Monitoreo del proyecto (03:30–04:30)

03:30–04:30 (60 s).
El plan combina logs JSON ECS, health sin detalles, UptimeRobot cada cinco minutos y Azure Monitor. INFO registra operaciones; WARN indica una condición anómala recuperable; ERROR requiere atención. La captura de las veinte cincuenta y siete muestra 23 842 peticiones, 0,44 por ciento de 5xx y media ponderada de 1,542 segundos. La peor media horaria es 146,9 segundos y supera el umbral crítico de quince: la evaluación es ERROR. El documento 36 relaciona estos picos con días de publicación y prescribe registrar ventanas y verificar después. No oculto el ERROR porque health responda UP. El registro previo muestra 210,35 segundos y se conserva separado. Una media no es p95 ni demuestra el 99 por ciento mensual, todavía en observación.
Fuente: Capítulo final, Monitoreo del proyecto · captura 07 y doc 36 §4.

### 6. Mantenimiento del proyecto (04:30–05:30)

04:30–05:30 (60 s).
El mantenimiento combina Scheduled dentro de Java con tareas del sistema operativo. En Windows, el Programador cumple la función de cron: salud cada quince minutos, métricas diarias y respaldo semanal. Las tres tareas terminaron con resultado cero; Salud además se ejecutó automáticamente en su horario. Requieren equipo, sesión iniciada y red. Azure conserva PITR durante siete días. La copia lógica incluye hashes y su verificación a SQL coincide en 29 tablas y 47 filas. Eso no equivale a restaurar una base completa: esa parte se omitió por credencial local inválida y PITR Azure no se ha ensayado. Las revisiones corrigieron retirada del cortafuegos, rutas y retención, con commits e5014d1 y e485b86 integrados en b819e54. Los volcados separados no garantizan una instantánea conjunta.
Fuente: Capítulo final, Mantenimiento del proyecto · capturas 08–09, doc 36 y evidencia §7.

### 7. Construcción del proyecto final (05:30–06:30)

05:30–06:30 (60 s).
El producto une las funciones de reservas y gestión con sus requisitos, servicios y pruebas. Los repositorios separan persistencia, los servicios aplican transacciones y las migraciones conservan el historial del esquema. POI genera el Excel agregado; Commons Lang ayuda a identificar textos de riesgo; Guava comprueba los totales y mide duración; Logback registra sin datos privados. En b819e54 hay 1173 commits y 178 merges; la captura de Actions muestra CI correcta del merge. Java representa 40,79 por ciento del producto y 56,87 al incluir pruebas: no altero el denominador. Declaro apoyo de asistentes de IA y debo demostrar dominio siguiendo una reserva hasta EXCLUDE e interpretando una prueba. El piloto y las integraciones externas siguen pendientes. Si se muestra una pantalla local, sustituye quince segundos de esta explicación.
Fuente: Capítulo final, Construcción del proyecto final · captura 10 y GitHub, b819e54.

### 8. Cierre (06:30–07:00)

06:30–07:00 (30 s).
El informe conserva los avances, explica la evolución y presenta evidencia de los cinco criterios finales. El núcleo web está publicado y sus resultados pueden rastrearse por commit y captura. Quedan validación con usuarios, piloto real, disponibilidad mensual y ensayos de recuperación completos. No los presento como cumplidos. Las preguntas de defensa y sus referencias al código están en el guion, fuera de estos siete minutos.
Fuente: Conclusiones · Matriz_Rubrica.md y Guion_Sustentacion.md.

## Demo opcional incluida en el tiempo

En 05:30–06:30, sustituya hasta 15 s por una pantalla de reserva o Agenda ya abierta con datos ficticios, o por su captura completa. Señale qué permisos calcula Java y regrese a la diapositiva. Si el entorno no responde de inmediato, continúe con la imagen; no use ese tiempo para iniciar sesiones ni diagnosticar. El cierre comienza a 06:30.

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
| ¿Qué métricas de rendimiento tiene? | T-43 registra p95 de disponibilidad 11 ms con 50 usuarios/300 s en V1 local, commit 1af9640. No se extrapola a Azure V2. La captura 07 del 08/12 muestra media 1,542 s, 0,44 % 5xx y peor hora 146,888 s (ERROR). El registro anterior contiene 1,541 s, 0,45 % y peor hora 210,35 s; son recogidas diferentes y no se mezclan. Memoria app 442 MB y conexiones máximas 31. Son medias/recursos de Azure, no p95 ni prueba de carga con negocios reales. |
| ¿Qué diferencia hay entre @Scheduled y cron? | `ProgramadorEventosWhatsApp` y los otros programadores viven dentro del proceso Java. Cron o Programador Windows dispara un proceso independiente con identidad, directorio, horario y política de fallos. Una anotación o receta no prueba que se ejecutó en producción. |
| ¿Qué tareas están activas? | El código define tareas condicionales; el cierre documenta procesadores externos desactivados. `ProgramadorRetencionWhatsApp` depende de retencion.habilitada. La evidencia FINAL acredita retención, abandono, retorno y trabajador IA activos, sin turnos sin clave, y tres tareas Windows instaladas/ejecutadas con 0. Entrada/salida WhatsApp apagadas. No afirmar conversaciones reales a partir del trabajador activo. |
| ¿Qué hace un backup funcional? | Crear una copia consistente y verificable, protegerla, revisar su frescura y restaurarla en un destino separado. `tools/respaldo.sh` y `restaurar.sh` comprueban salida y conteos; los scripts V2 respaldo-produccion.ps1 y verificar-respaldo.ps1 tienen evidencia FINAL: copia, hash y restauración a SQL con 29 tablas/47 filas. La restauración completa en base se omitió por credencial local inválida. No ejecutar scripts V1 sobre producción V2 por analogía. |
| ¿RPO y RTO son lo mismo? | RPO 24 h limita la pérdida de datos tolerada; RTO 4 h limita el tiempo de recuperación. El ensayo local V1 de 56 filas no prueba el RTO de Azure. Véase `docs/pruebas/recuperacion.md`. |
| ¿Ha restaurado PITR en Azure? | No hay evidencia disponible al corte. PITR de 7 días está configurado, pero no se declara ensayado. `platform/respaldo/RestauracionNegocioIT` prueba restauración lógica aislada local; es otro mecanismo. |
| ¿Cómo despliega y revierte? | `backend/pom.xml` perfil con-frontend produce el jar único. El doc 35 registra respaldo, subida/hash, ensayo, parada/copia/arranque y verificación. En c936eb7 no cambió el esquema: basta el jar anterior verificado; una migración requiere plan específico. |
| ¿Qué corrigió la revisión de cierre? | `platform/InvitacionService.java` verifica suscripción antes de aceptar/registrar (ca3b394). `billing/SuscripcionService.java` toma cerrojo 141414 y rechaza plan con cupo insuficiente (b1dbcf3). Buscar las clases por nombre si cambia su subcarpeta. `InvitacionSuscripcionIT` y `SuscripcionCupoIT` prueban bordes y carreras. |
| ¿Para qué usa las librerías exigidas? | `ReporteExcelService`: POI crea XLSX; Commons Lang detecta prefijos y POI aplica quotePrefixed; Guava comprueba que conteos sumen y mide duración; SLF4J/Logback registra el evento. No son dependencias decorativas. |
| ¿Cómo demuestra la autoría con asistentes? | Declarar su uso, explicar una decisión y reproducir su prueba. Seguir `ReservaController → ReservaService → ReservaRepository → EXCLUDE`, interpretar un rechazo y justificar el procedimiento de recuperación. No afirmar haber escrito manualmente todo ni presentar las notas como certificación de dominio. |


| ¿Por qué aparece ERROR aunque health esté UP? | La captura 07 muestra peor media horaria 146,888 s, por encima del crítico de 15 s. `tools/v2/operacion/metricas-azure.ps1` evalúa recursos e histórico además del estado actual. Doc 36 §4 vincula los picos con publicaciones; no se declara RNF-02 cumplido. |
| ¿Qué corrigieron las revisiones de operación? | `e5014d1` comprueba retirada del cortafuegos, rutas y nombres, empareja métricas por tiempo y retiene tras verificar. `e485b86` añade reconciliación diaria de regla residual, valida 1–520 semanas y rutas canónicas, y tolera estado incompleto. Evidencia V2-PROY §7; merge `b819e54`. |

## Fuentes de las cifras

- Capturas 01–03, 08/12, árbol b819e54 / servicio c936eb7: 899 frontend en 89 archivos (42 s), 105 pruebas de seguridad en ocho clases (0 fallos), 11/11 controles públicos.
- Captura 04: empaquetado Maven con skipTests, BUILD SUCCESS, jar 138,2 MB. No implica publicación ni verify.
- Captura 07, 20:57: 23 842 peticiones, 106 5xx, 524 4xx, 0,44 %, media 1,542 s, peor hora 146,888 s y evaluación ERROR. Doc 36 §4 explica los picos de publicación; la evidencia anterior registra 210,35 s y se conserva separada.
- Capturas 08–09 y evidencia FINAL: tres tareas con resultado 0; copia 29 tablas/47 filas verificada a SQL, sin ensayo completo base/PITR. Revisión y correcciones a002be5/e5014d1/e485b86, merge b819e54.
- Captura 10 y git rev-list b819e54: 1173 commits, 178 merges; Java producto 40,79 % y con pruebas 56,87 %. Captura Actions: 72 ejecuciones y CI del merge correcta en 11:32.
- Cierre histórico: doc 35 y docs/pruebas/v2-cierre-196.md (4372 antes de C-3 y 74 focales posteriores); docs/v2/pruebas/v2-cierre/README.md (136 E2E, 91 capturas, código 4eb58ea publicado c936eb7).
- Índice, fechas y horas de todas las capturas: docs/v2/pruebas/v2-proy/capturas/LEEME.md, commit 6185148.
