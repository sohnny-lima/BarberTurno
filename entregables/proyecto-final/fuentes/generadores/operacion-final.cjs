const {P,H,T,S}=require('./contenido.cjs');
const {raiz,fs,path}=require('./runtime.cjs');
const archivo=path.join(raiz,'docs/v2/pruebas/v2-proy/README.md');
const texto=fs.readFileSync(archivo,'utf8');
const final=/^ESTADO:\s*FINAL\b/m.test(texto);
if(!final) throw new Error('La evidencia operativa ya incorporada requiere ESTADO: FINAL antes de regenerar.');
const estado={existe:true,final:true,referencia:'6337dce',fecha:'08/12/2026 20:35 Lima',nota:'Documento 36 y evidencia V2-PROY FINAL, operación versionada en a002be5 del 08/12. Aplicación c936eb7.'};
const paginas=[
 {titulo:'10 Monitoreo registros y salud',bloques:[
 P('El plan de monitoreo del documento 36 reúne logs, salud, disponibilidad, rendimiento y capacidad. Sus fuentes son Azure Monitor, UptimeRobot y tareas del equipo del responsable, sin activar Application Insights ni Log Analytics. La aplicación observada es c936eb7; la configuración operativa V2-DA-174/175 y su evidencia FINAL son del 08/12/2026, versionada en a002be5.'),
 H('Registros estructurados y niveles'),
 P('prod activa ECS en Logback. Se observaron INFO de arranque, Tomcat y Actuator, y WARN por WhatsApp sin configurar y conexión del pool invalidada. ERROR corresponde a fallos que requieren acción, con información saneada; DEBUG se reserva al desarrollo. Los scripts escriben JSON por línea con event.action y labels. No se registran contraseñas, JWT, cookies ni correos completos.'),
 {tipo:'codigo',t:'Extracto real abreviado, 04/12/2026 (UTC):\n{"@timestamp":"2026-12-04T12:33:19.673479691Z",\n "log":{"level":"WARN","logger":"com.zaxxer.hikari.pool.PoolBase"},\n "message":"HikariPool-1 - Failed to validate connection … (This connection has been closed.) …"}'},
 T(['Herramienta','Frecuencia y control','Evidencia / respuesta'],[
 ['Actuator y App Service','Health sin detalles; check de plataforma cada minuto y Always On.','UP/200 o DOWN/503. El endpoint no expone componentes ni métricas privadas.'],
 ['UptimeRobot 804331244','HTTPS externo cada 5 min, correo.','Complementa las tareas locales cuando el equipo del responsable está apagado.'],
 ['Azure Monitor','Métricas de plataforma; resumen diario 07:00 por metricas-azure.ps1.','WARN/ERROR según umbral, código 2 si hay nivel crítico. Archivos e histórico local.'],
 ['Tarea Salud','Cada 15 min, timeout 20 s, caída confirmada con 2 fallos seguidos.','08/12 20:30 automática: HTTP 200, UP, 813 ms. Registro y código 1 si caída.'],
 ],[25,37,38]),
 P('V2-DA-175 activó la conservación de salida del contenedor en el sistema de archivos de App Service (límite 100 MB). Antes faltaba ese histórico consultable. Los registros operativos permanecen fuera del repositorio en el directorio de operación del responsable.'),
 S('Fuentes: docs/v2/36-monitoreo-mantenimiento.md §§1–3; pruebas/v2-proy/README.md §§1,3–4, ESTADO: FINAL 08/12 20:35; registros-produccion-ecs.jsonl. Configuración operativa a002be5, aplicada a c936eb7.') ]},
 {titulo:'10 Métricas clave y plan de monitoreo',bloques:[
 P('Azure Monitor, periodo de 720 horas del 08/11 al 08/12/2026: 23 794 peticiones, 106 respuestas 5xx y 499 respuestas 4xx. La tasa 5xx fue 0,45 %. El tiempo indicado es media ponderada, no p95. Son 30 días que incluyen despliegues y versiones anteriores a c936eb7; no describen carga de barberías reales ni certifican RNF-02.'),
 T(['Métrica','Valor real 30 días','Aviso','Crítico'],[
 ['Tasa 5xx','0,45 %','≥1 %','≥5 %'],
 ['Respuesta media ponderada','1,541 s (WARN)','≥1,5 s','≥3 s'],
 ['Peor media horaria','210,35 s','≥5 s','≥15 s'],
 ['Memoria app máxima','442 MB','≥1200 MB','≥1500 MB'],
 ['CPU PostgreSQL media / peor hora','11,09 % / 32,49 %','≥80 %','≥95 %'],
 ['Memoria PostgreSQL máxima','95,17 %','≥95 %','≥98 %'],
 ['Almacenamiento PostgreSQL','13,27 %','≥80 %','≥90 %'],
 ['Conexiones activas máximas','31','≥40','≥47'],
 ['Health: latencia / falta de UP','~0,8 s en muestras','>3000 ms / 1 fallo','20 s timeout / 2 fallos'],
 ],[35,29,18,18]),
 H('Observaciones y acciones levantadas'),
 P('Los picos de latencia/5xx coinciden con días de publicación. Se conserva el despliegue en dos fases y se registran ventanas de mantenimiento. El umbral de memoria PostgreSQL de 90 % producía avisos frecuentes por caché; el plan lo ajustó a 95/98 %. Una muestra de 95,17 % aún alcanza el nuevo aviso. El WARN de Hikari del 04/12 se vigila: el pool descartó la conexión; ajustar maxLifetime queda condicionado a recurrencia, no se afirma un cambio aplicado.'),
 P('La ejecución programada de las últimas 24 h del 08/12 registró 765 peticiones, 0 % 5xx y media de 0,015 s. No sustituye el periodo de 30 días. El primer control de salud marcó CUERPO_INVALIDO por tratar bytes del tipo Actuator como texto; se corrigió el script y se conservaron tanto el fallo como las muestras UP posteriores.'),
 P('Plan: revisar diariamente tareas, WARN/ERROR y correo. Ante caída, confirmar health, revisar app/base y logs, recuperar con procedimiento aprobado y anotar inicio/fin/causa. Mensualmente, conciliar disponibilidad y mantenimiento. RNF-02 ≥99 % sigue en observación: para noviembre se calcula 1 − caída fuera de mantenimiento / (43 200 − mantenimiento), sin declararlo cumplido por estas métricas.'),
 S('Fuentes: doc 36 §§4,6–7 y evidencia V2-PROY FINAL §2. Recogida 08/12, metricas-azure.ps1 -Horas 720. Operación a002be5; aplicación c936eb7. RNF-01 p95 ≤2 s es un requisito distinto de la media aquí medida.') ]},
 {titulo:'11 Mantenimiento tareas automatizadas',bloques:[
 P('La operación combina trabajos dentro del jar y tareas del sistema. ConfiguracionProgramador habilita @EnableScheduling salvo en restauracion. La evidencia FINAL distingue un trabajador activo sin trabajo de una integración realmente habilitada: la IA no tiene clave y los procesadores de entrada/salida de WhatsApp están desactivados.'),
 T(['@Scheduled de aplicación','Intervalo','Estado documentado en producción'],[
 ['ProgramadorRetencionWhatsApp.ejecutar','1 h','Activo: aplica retención por fases.'],
 ['abandonarTurnosIA','30 s','Activo: cierra textos temporales vencidos.'],
 ['ProgramadorRetornoWhatsApp','5 min','Activo: devuelve conversaciones humanas inactivas.'],
 ['ProgramadorTurnosIA','1 s','Activo, sin turnos sin clave de IA. IA productiva desactivada.'],
 ['ProgramadorEventos / SalidaWhatsApp','1,5 s / 2 s','Ambos desactivados en producción, sin Meta.'],
 ],[44,16,40]),
 H('Programador de tareas de Windows como equivalente funcional a cron'),
 T(['Tarea instalada','Horario','Resultado observado el 08/12'],[
 ['BarberIA/Salud','Cada 15 min','20:30 automática; resultado 0; próxima 20:45.'],
 ['BarberIA/Metricas','Diaria 07:00','Lanzada desde el programador 20:24:37; resultado 0; próxima 09/12 07:00.'],
 ['BarberIA/Respaldo','Domingo 03:00','Lanzada desde el programador 20:25:33; resultado 0; próxima 13/12 03:00.'],
 ],[29,24,47]),
 P('Las tres tareas se lanzaron con Start-ScheduledTask; Salud además se ejecutó sola en su horario. instalar-tareas.ps1 usa el usuario actual, sin contraseñas guardadas, StartWhenAvailable, red disponible, límite de tiempo y sin instancias simultáneas. Equivalencias cron: */15 * * * * para Salud, 0 7 * * * para Métricas y 0 3 * * 0 para Respaldo. Cron y Programador Windows no son el mismo programa.'),
 P('Los scripts registran su estado y mantienen salidas fuera de Git. El principal usa LogonType Interactive: se requiere equipo encendido, sesión del usuario iniciada y red. StartWhenAvailable recupera horarios perdidos cuando se cumplen esas condiciones; UptimeRobot y Azure cubren la supervisión externa. Se revisan a diario última salida, fecha y antigüedad del respaldo.'),
 S('Fuentes: doc 36 §5 y evidencia FINAL §§4,6. Código @Scheduled de c936eb7; nuevas tareas y tools/v2/operacion/ del 08/12, commit a002be5. Los scripts operativos se ejecutaron el 08/12 para obtener la evidencia de las capturas 08 y 09. Estas comprobaciones no redesplegaron la aplicación ni modificaron datos de producción.') ]},
 {titulo:'11 Copias recuperación y procedimientos',bloques:[
 T(['Protección','Periodicidad y objetivo','Evidencia y límite'],[
 ['PITR Azure (principal)','Continua, 7 días; objetivo RPO ≤24 h.','Retención confirmada; geo-redundancia desactivada. PITR en servidor nuevo sin ensayo.'],
 ['Copia lógica (segunda ubicación)','Domingo 03:00; retención 8 semanas; objetivo adicional ≤7 días.','Tarea 08/12: 29 tablas, 47 filas, Flyway 123, 0 negocios, 189,3 s. Archivo y manifiesto SHA-256.'],
 ['Verificación automática','Al terminar cada copia lógica.','Hash y restauración a SQL: 29 tablas/47 filas coinciden en 0,3 s. Restauración completa en base omitida por credencial inválida.'],
 ['Exportación por negocio','Bajo demanda, restauración aislada local.','ExportacionNegocioIT 6, RestauracionNegocioIT 8, PerfilRestauracionIT 1. No equivale a PITR.'],
 ],[26,32,42]),
 P('respaldo-produccion.ps1 abre una regla temporal solo para la IP del equipo, conecta con TLS verify-full, cuenta antes/después y separa esquema, plataforma y cada negocio respetando RLS. Retira siempre la regla; ante fallo conserva carpeta FALLIDO y no ejecuta retención. El manifiesto registra hashes. Esta ejecución produjo esquema.dump (174 154 B) y plataforma.dump (9 223 B); no recorrió negocio-N.dump porque había 0 barberías.'),
 H('Observaciones y procedimientos'),
 P('Un primer intento falló al contar una colección de un elemento en PowerShell: se corrigió y se retiró la regla. El segundo respaldo fue válido, pero falló la restauración por credencial administrativa local. Se añadió la comprobación a SQL, que pasó; no se oculta la falta de un ensayo completo en base ni de PITR Azure.'),
 P('Diariamente: instalar-tareas.ps1 -Mostrar, última copia verificada y WARN/ERROR. Mensualmente: revisar disponibilidad, cuatro copias semanales y ensayar restauración completa. Ante recuperación: seleccionar copia, restaurar en destino nuevo autorizado, comparar recuentos/permisos y usar versión compatible; promover solo tras validar salud y flujos. Objetivo RTO ≤4 h, aún sin prueba PITR. Ante fallo tras publicar, aplicar la reversión específica del jar/esquema.'),
 P('Scripts: comun.ps1 (configuración y registro), vigilar-salud.ps1, metricas-azure.ps1, respaldo-produccion.ps1, verificar-respaldo.ps1 e instalar-tareas.ps1. El ensayo V1 de 9 tablas/56 filas en 3,389 s y la restauración lógica V2 local son antecedentes, no tiempos de recuperación Azure.'),
 S('Fuentes: doc 36 §§5.3–7; evidencia V2-PROY FINAL §5, 08/12, commit a002be5, producción c936eb7. Restauración por negocio: evidencia v2-saas §2.4 (61e1b81); recuperación V1: cierre 68d5b5a.') ]},
];
module.exports={estado,paginas};
