const {P,H,T,S}=require('./contenido.cjs');
const {raiz,fs,path}=require('./runtime.cjs');
const archivo=path.join(raiz,'docs/v2/pruebas/v2-proy/README.md');
const texto=fs.readFileSync(archivo,'utf8');
const final=/^ESTADO:\s*FINAL\b/m.test(texto);
if(!final) throw new Error('La evidencia operativa ya incorporada requiere ESTADO: FINAL antes de regenerar.');
const estado={existe:true,final:true,referencia:'6337dce',fecha:'09/12/2026 04:03 Lima',nota:'Documento 36 y evidencia V2-PROY FINAL ampliados el 09/12: disponibilidad, restauración local completa y seguridad operativa. Aplicación c936eb7.'};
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
 P('Plan: revisar diariamente tareas, WARN/ERROR y correo. Ante caída, confirmar health, revisar app/base y logs, recuperar con procedimiento aprobado y anotar inicio/fin/causa. Mensualmente, conciliar disponibilidad y mantenimiento. Noviembre cumple RNF-02 ≥99 % con el método declarado; diciembre se conciliará el 01/01/2027. La conciliación del mes civil se distingue de estas métricas móviles de 720 h.'),
 {...H('Disponibilidad de noviembre y conciliación mensual'),paginaNueva:true},
 T(['Indicador del mes civil de noviembre','Resultado'],[
 ['Fuera de mantenimiento (RNF-02)','99,965 %: 15 min de caída / 43 122,5 min computables.'],
 ['Peor caso, sin exclusiones','99,786 %: 92,5 min de caída / 43 200 min.'],
 ['Mantenimiento declarado','77,5 min; cálculo sin redondeos intermedios.'],
 ['Tarea mensual instalada','\\BarberIA\\Disponibilidad: día 1, 07:30; ejecutada con resultado 0. Próxima: 01/01/2027.'],
 ],[45,55]),
 P('La consulta HealthCheckStatus cubre el mes civil de Lima con 8 640 intervalos de 5 min: 8 627 correctos, 3 con media 0 y 10 sin muestra. Fórmula RNF-02: 100 × (1 − 15 / (43 200 − 77,466667)) = 99,965215402 %. Peor caso: 100 × (1 − 92,466667 / 43 200) = 99,785956790 %. Las caídas registradas completan la métrica sin duplicar minutos.'),
 P('Límites del método: métrica de plataforma cada 5 min; un intervalo sin muestra cuenta como caída; ventana del 11/11 estimada; límites del 18/11 aproximados y completados con el registro; caída del 30/11 tomada del registro porque Azure no la refleja. Las ventanas retrospectivas no prueban aviso previo. UptimeRobot no se consultó; no se afirma disponibilidad externa continua. Diciembre se conciliará el 01/01/2027.'),
 S('Fuentes: doc 36 §§4,6–7, V2-DA-176; evidencia V2-PROY README.md §§2,8–9 y disponibilidad-2026-11.json; captura 11 del 09/12 04:03. Métricas de 720 h: recogida 08/12, metricas-azure.ps1, operación a002be5 y aplicación c936eb7. RNF-01 p95 ≤2 s es distinto de la media medida.') ]},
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
 T(['Tarea instalada','Horario','Resultado observado el 08 y 09/12'],[
 ['BarberIA/Salud','Cada 15 min','20:30 automática; resultado 0; próxima 20:45.'],
 ['BarberIA/Metricas','Diaria 07:00','Lanzada desde el programador 20:24:37; resultado 0; próxima 09/12 07:00.'],
 ['BarberIA/Disponibilidad','Día 1, 07:30','Instalada y lanzada el 09/12; resultado 0; próxima 01/01/2027 07:30.'],
 ['BarberIA/Respaldo','Domingo 03:00','Lanzada desde el programador 20:25:33; resultado 0; próxima 13/12 03:00.'],
 ],[29,24,47]),
 P('Las cuatro tareas se lanzaron con Start-ScheduledTask y terminaron con resultado 0; Salud además se ejecutó sola en su horario. instalar-tareas.ps1 usa el usuario actual, sin contraseñas guardadas, StartWhenAvailable, red disponible, límite de tiempo y sin instancias simultáneas. Equivalencias cron: */15 * * * * para Salud, 0 7 * * * para Métricas, 30 7 1 * * para Disponibilidad y 0 3 * * 0 para Respaldo. Cron y Programador Windows no son el mismo programa.'),
 P('Los scripts registran su estado y mantienen salidas fuera de Git. El principal usa LogonType Interactive: se requiere equipo encendido, sesión del usuario iniciada y red. StartWhenAvailable recupera horarios perdidos cuando se cumplen esas condiciones; UptimeRobot y Azure cubren la supervisión externa. Se revisan a diario última salida, fecha y antigüedad del respaldo.'),
 S('Fuentes: doc 36 §5 y evidencia FINAL §§4,6. Código @Scheduled de c936eb7; nuevas tareas y tools/v2/operacion/ del 08/12, commit a002be5. Las capturas 08 y 09 se sustituyeron el 09/12 a las 04:03: muestran las cuatro tareas y la restauración completa en base. Estas comprobaciones no redesplegaron la aplicación ni modificaron datos de producción.') ]},
 {titulo:'11 Copias recuperación y procedimientos',bloques:[
 T(['Protección','Periodicidad y objetivo','Evidencia y límite'],[
 ['PITR Azure (principal)','Continua, 7 días; objetivo RPO ≤24 h.','Retención confirmada; geo-redundancia desactivada. Ensayo del 09/12: tres restauraciones Ready en 7,3, 7,3 y 8,3 min, PostgreSQL 18 y base presente. Tercera: SQL 123|29|0, igual que producción; RTO ≈11 min (RNF-09 ≤4 h), total 12,6 min; temporal borrado.'],
 ['Copia lógica (segunda ubicación)','Domingo 03:00; retención 8 semanas; objetivo adicional ≤7 días.','Tarea 08/12: 29 tablas, 47 filas, Flyway 123, 0 negocios, 189,3 s. Archivo y manifiesto SHA-256.'],
 ['Verificación automática','Al terminar cada copia lógica.','Hash y restauración a SQL correctos. El 09/12, respaldo 20261208-205012 restaurado en base nueva del PostgreSQL local: 29 tablas y 47 filas coinciden, 9,7 s, base temporal eliminada.'],
 ['Exportación por negocio','Bajo demanda, restauración aislada local.','ExportacionNegocioIT 6, RestauracionNegocioIT 8, PerfilRestauracionIT 1. No equivale a PITR.'],
 ],[26,32,42]),
 P('respaldo-produccion.ps1 abre una regla temporal solo para la IP del equipo, conecta con TLS verify-full, cuenta antes/después y separa esquema, plataforma y cada negocio respetando RLS. Retira siempre la regla; ante fallo conserva carpeta FALLIDO y no ejecuta retención. El manifiesto registra hashes. Esta ejecución produjo esquema.dump (174 154 B) y plataforma.dump (9 223 B); no recorrió negocio-N.dump porque había 0 barberías.'),
 H('Observaciones y procedimientos'),
 P('Un primer intento falló al contar una colección de un elemento en PowerShell: se corrigió y se retiró la regla. El segundo respaldo fue válido, pero inicialmente falló la restauración por credencial administrativa local. El 09/12 se restableció la credencial y se verificó la restauración completa del respaldo 20261208-205012 en una base nueva: 29 tablas y 47 filas coinciden, 9,7 s, base temporal eliminada. La verificación semanal incluye SQL y base. El ensayo PITR del 09/12 detectó que la clave disponible de btadmin no era la vigente: se restableció una aleatoria solo en el temporal. El 13/12 el responsable restableció la clave de producción. ensayo-pitr.ps1 (V2-DA-178) incorpora los siete hallazgos corregidos de la revisión de Gemini; evidencia textual en README §9, sin captura nueva.'),
 P('Diariamente: instalar-tareas.ps1 -Mostrar, última copia verificada y WARN/ERROR. Mensualmente: revisar disponibilidad, cuatro copias semanales y ensayar restauración completa. Ante recuperación: seleccionar copia, restaurar en destino nuevo autorizado, comparar recuentos/permisos y usar versión compatible; promover solo tras validar salud y flujos. El ensayo PITR midió ≈11 min hasta consultar los datos (RNF-09: RTO ≤4 h); no incluyó promover el temporal ni cambiar la URL de la aplicación. Ante fallo tras publicar, aplicar la reversión específica del jar/esquema.'),
 P('Scripts: comun.ps1 (configuración y registro), vigilar-salud.ps1, metricas-azure.ps1, disponibilidad-mensual.ps1, respaldo-produccion.ps1, verificar-respaldo.ps1, instalar-tareas.ps1 y ensayo-pitr.ps1. El ensayo V1 de 9 tablas/56 filas en 3,389 s y la restauración lógica V2 local son antecedentes, no tiempos de recuperación Azure.'),
 H('Seguridad operativa y herramientas de la demostración'),
 P('Se detectó que tools/demo-azure/retirar.ps1 habría borrado la base de producción: desde V2-CONS producción utiliza la base y los roles de la demostración. V2-DA-177 añadió una guarda de falla cerrada en cinco scripts, antes de cualquier acción real. La validación reunió 49 comprobaciones sin red y una comprobación real de solo lectura que rechazó actuar sobre producción. Gemini revisó cinco hallazgos y todos se corrigieron; no se borró la base.'),
 P('Cortafuegos depurado el 09/12/2026 a las 09:06: el responsable retiró 44 de 44 reglas sobrantes (una manual de octubre y 43 demo-v2-*), con respaldo JSON previo. Quedan las 13 app-*; la salud siguió en UP y una segunda ejecución encontró 0 sobrantes.'),
 S('Fuentes: doc 36 §§5.3,7–8, V2-DA-177/178; evidencia V2-PROY README.md §§5,9: cortafuegos y ensayo PITR ejecutados el 09/12 (253e005 y 1c987a0), sin redespliegue de c936eb7. Restauración por negocio: v2-saas §2.4 (61e1b81); recuperación V1: 68d5b5a.') ]},
];
module.exports={estado,paginas};
