// Diagramas técnicos regenerados desde el código y las migraciones, sin consultar bases.
const {raiz, dep, fs, path} = require('./runtime.cjs');
process.env.PLAYWRIGHT_BROWSERS_PATH = path.join(raiz,'frontend/tmp/navegadores');
const {chromium} = dep('@playwright/test');
const out=path.join(__dirname,'diagramas'); fs.mkdirSync(out,{recursive:true});
const E=s=>String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
function svg(w,h,body){return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" font-family="Calibri,Arial,sans-serif"><defs><marker id="a" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0,0 L10,5 L0,10 z" fill="#145c43"/></marker></defs><rect width="${w}" height="${h}" fill="white"/>${body}</svg>`;}
const txt=(x,y,s,size=22,color='#14231d',bold=false)=>`<text x="${x}" y="${y}" font-size="${size}" fill="${color}" ${bold?'font-weight="700"':''}>${E(s)}</text>`;
function box(x,y,w,h,title,lines,fill='#eef5f1'){return `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="8" fill="${fill}" stroke="#9fb3aa"/>`+txt(x+18,y+32,title,28,'#145c43',true)+lines.map((s,i)=>txt(x+18,y+66+i*29,s,24)).join('');}
const arrow=(x,y,xx,yy)=>`<path d="M${x},${y} L${xx},${yy}" stroke="#145c43" fill="none" stroke-width="3" marker-end="url(#a)"/>`;
let a=txt(40,48,'BarberIA  Arquitectura de la versión publicada',32,'#145c43',true)+txt(40,80,'c936eb7 · 02/12/2026 · monolito modular · Flyway 123',22);
a+=box(40,130,330,220,'Navegador y PWA',['Angular 22','Roles y rutas por barbería','Permisos recibidos de Java','Caché solo de recursos públicos']);
a+=arrow(370,230,455,230)+txt(380,208,'HTTPS',18);
a+=box(455,130,690,520,'Azure App Service  Linux B1',['Java 21 · Spring Boot 4.1.1 · jar único','Spring Security: sesión JWT + CSRF','Resolutor de negocio + RLS transaccional','Controladores REST y DTO validados','Servicios: reservas, agenda, clientes, reportes','Plataforma, equipo, suscripciones y auditoría','Repositorios JPA y restricciones PostgreSQL','Actuator health y logs ECS','Always On · HTTPS Only']);
a+=arrow(1145,310,1230,310)+txt(1150,285,'JDBC TLS',18);
a+=box(1230,130,340,350,'PostgreSQL 18',['Flexible Server','barberturno_v2_demo','Rol app sin BYPASSRLS','RLS forzada por negocio','EXCLUDE y claves foráneas','V1 + V100–V123','PITR configurado: 7 días']);
a+=box(40,410,330,240,'Integraciones inactivas',['WhatsApp automatizado','Google OAuth y correo SMTP','Proveedor de IA','Implementadas y probadas','Sin uso real en producción'],'#f5f5f4');
a+=box(40,710,720,140,'Construcción y entrega',['Maven Wrapper -Pcon-frontend incorpora Angular al jar','Git y CI verifican backend y frontend antes del despliegue']);
a+=box(800,710,770,140,'Operación y límites',['Health público sin detalles · supervisión externa documentada','0 barberías reales · piloto pendiente · base V1 preservada']);
a=txt(20,45,'BarberIA  Arquitectura publicada',34,'#145c43',true)+txt(20,82,'c936eb7 · Java 21 · Flyway 123 · 02/12/2026',25);
a+=box(20,125,280,230,'Angular 22 y PWA',['Vista y navegación','Papeles por negocio','Permisos de Java','Caché pública']);
a+=box(345,125,500,440,'App Service Linux B1',['Spring Boot 4.1.1','REST, DTO y reglas en Java','Seguridad, permisos y CSRF','Transacciones y repositorios','Actuator y registros ECS','Interfaz y API en un jar','Always On y HTTPS']);
a+=box(900,125,280,270,'PostgreSQL 18',['Flexible Server','RLS y EXCLUDE','Flyway 123','TLS verificado','PITR: 7 días']);
a+=arrow(300,220,345,220)+txt(304,204,'TLS',18)+arrow(845,270,900,270)+txt(850,252,'TLS',18);
a+=box(20,400,280,240,'Canales inactivos',['Bot de WhatsApp','Google y SMTP','Proveedor de IA','Pruebas / Sandbox'],'#f5f5f4');
a+=box(345,625,835,155,'Operación documentada',['Azure Monitor, UptimeRobot y health','Tareas Windows: salud, métricas y copia','0 barberías reales · piloto pendiente']);
a+=txt(20,840,'Maven y CI verifican el producto. Activaciones y aceptación real se declaran por separado.',25);
fs.writeFileSync(path.join(out,'arquitectura.svg'),svg(1200,880,a));
// Inventario completo de tablas: nombres extraídos, agrupación y relaciones significativas curadas.
const dir=path.join(raiz,'backend/src/main/resources/db/migration');
const sql=fs.readdirSync(dir).filter(x=>/^V\d+__.*\.sql$/.test(x)).map(x=>fs.readFileSync(path.join(dir,x),'utf8')).join('\n');
const tablas=[...sql.matchAll(/CREATE TABLE\s+(\w+)/g)].map(x=>x[1]).sort();
fs.writeFileSync(path.join(out,'inventario-tablas.json'),JSON.stringify({version:123,tablas},null,2)+'\n');
const core=[
 ['usuario',['PK id · identidad global','rol_plataforma · activo']],
 ['negocio',['PK id · slug único','estado · reglas · contacto (V123)']],
 ['membresia',['FK usuario_id / negocio_id','rol · estado']],
 ['cliente',['FK negocio_id / usuario_id','nota_equipo y autor/fecha (V123)']],
 ['barbero',['FK negocio_id / usuario_id','perfil · activo']],
 ['servicio',['FK negocio_id','duracion_min · precio · activo']],
 ['jornada',['FK negocio_id / barbero_id','día · inicio · fin']],
 ['bloqueo',['FK negocio_id / barbero_id','inicio · fin']],
 ['reserva',['FK negocio / cliente / barbero / servicio','inicio · fin · estado · EXCLUDE']],
 ['auditoria_reserva',['FK negocio_id / reserva_id','actor · acción · instante']],
 ['notificacion',['FK negocio_id / usuario_id','reserva · tipo · leída']],
 ['invitacion',['FK negocio / usuario / barbero','rol · ficha hash · caducidad']],
 ['suscripcion',['PK/FK negocio_id · V121','plan · modalidad · vigencia']],
 ['pago_suscripcion',['FK negocio_id / registrado_por','importe · periodo · inmutable']],
 ['auditoria_plataforma',['FK actor / negocio / objetivo','acción · instante (V122 exportación)']],
 ['vinculo_cliente',['PK negocio_id / usuario_id','FK negocio / usuario · acceso a ficha']],
 ['identidad_externa',['FK usuario_id · V119','proveedor · sujeto']],
 ['recuperacion_acceso',['FK usuario_id · V120','ficha hash · vigencia · consumo']],
];
let m=txt(35,42,'Modelo de datos V123  Identidad y operación',32,'#145c43',true)+txt(35,78,'Relaciones principales 1:N y 1:1. Cada tabla operativa conserva su FK a negocio.',21);
const ebox=(name,x,y,w=340)=>{const row=core.find(r=>r[0]===name);return box(x,y,w,140,row[0],row[1],'#f4f7f5');};
m+=ebox('usuario',30,120)+ebox('membresia',430,120)+ebox('negocio',890,120)+ebox('suscripcion',1290,120,300);
m+=ebox('cliente',30,420)+ebox('reserva',430,420,400)+ebox('barbero',890,420)+ebox('pago_suscripcion',1290,420,300);
m+=ebox('servicio',30,750)+ebox('auditoria_reserva',430,750,400)+ebox('jornada',890,750)+ebox('bloqueo',1290,750,300);
m+=arrow(370,185,430,185)+txt(378,170,'1:N',18);
m+=arrow(770,185,890,185)+txt(805,170,'N:1',18);
m+=arrow(1230,185,1290,185)+txt(1240,170,'1:1',18);
m+=arrow(200,260,200,420)+txt(211,345,'1:N',20);
m+=arrow(1060,260,1060,420)+txt(1071,345,'1:N',20);
m+=arrow(370,490,430,490)+txt(378,475,'1:N',18);
m+=arrow(890,490,830,490)+txt(842,475,'1:N',18);
m+=arrow(200,750,530,560)+txt(290,645,'1:N',20);
m+=arrow(630,560,630,750)+txt(641,660,'1:N',20);
m+=arrow(1060,560,1060,750)+txt(1071,660,'1:N',20);
m+=arrow(1150,560,1440,750)+txt(1310,655,'1:N',20);
m+='<path d="M1230,230 L1260,230 L1260,340 L1440,340 L1440,420" fill="none" stroke="#145c43" stroke-width="3" marker-end="url(#a)"/>'+txt(1340,325,'1:N negocio',18);
m+=txt(35,945,'V123: negocio.whatsapp_publico y cliente.nota_equipo, nota_actualizada_en y nota_actualizada_por.',23);
m+=txt(35,990,'Extensiones del núcleo: invitacion, notificacion, vinculo_cliente, auditoria_plataforma, identidad_externa y recuperacion_acceso.',21);
m+=txt(35,1030,'La seguridad y claves completas están en las migraciones. Las 10 tablas de canales se muestran en la vista complementaria.',21);
const simple={usuario:['PK id','identidad global'],membresia:['FK usuario / negocio','rol · estado'],negocio:['PK id · slug único','reglas · contacto V123'],cliente:['FK negocio / usuario','nota_equipo (V123)'],reserva:['FK cliente / barbero','FK servicio · intervalo'],barbero:['FK negocio / usuario','perfil · activo'],servicio:['FK negocio','duración · precio'],auditoria_reserva:['FK negocio / reserva','actor · acción'],jornada:['FK negocio / barbero','día · inicio · fin'],bloqueo:['FK negocio / barbero','inicio · fin'],suscripcion:['PK/FK negocio','plan · vigencia'],pago_suscripcion:['FK negocio / autor','periodo · monto']};
m=txt(20,45,'Modelo V123  Identidad y operación',34,'#145c43',true)+txt(20,82,'Relaciones principales. Las tablas locales conservan FK a negocio.',25);
const node=(n,x,y)=>box(x,y,340,140,n,simple[n],'#f4f7f5');
m+=node('usuario',20,120)+node('membresia',420,120)+node('negocio',820,120);
m+=node('cliente',20,350)+node('reserva',420,350)+node('barbero',820,350);
m+=node('servicio',20,580)+node('auditoria_reserva',420,580)+node('jornada',820,580);
m+=node('suscripcion',20,810)+node('pago_suscripcion',420,810)+node('bloqueo',820,810);
m+=arrow(360,185,420,185)+txt(370,168,'1:N',21)+arrow(760,185,820,185)+txt(770,168,'N:1',21);
m+=arrow(190,260,190,350)+txt(202,310,'1:N',22)+arrow(990,260,990,350)+txt(1002,310,'1:N',22);
m+=arrow(360,420,420,420)+txt(370,403,'1:N',21)+arrow(820,420,760,420)+txt(770,403,'1:N',21);
m+=arrow(190,580,470,490)+txt(300,520,'1:N',22)+arrow(590,490,590,580)+txt(602,542,'1:N',22);
m+=arrow(990,490,990,580)+txt(1002,542,'1:N',22);
m+='<path d="M1160,450 L1180,450 L1180,880 L1160,880" fill="none" stroke="#145c43" stroke-width="3" marker-end="url(#a)"/>';
m+=txt(20,1000,'V123 añade contacto al negocio y nota privada al cliente, con fecha y autor.',25);
m+=txt(20,1040,'Extensiones: invitacion, notificacion, vinculo_cliente, auditoria_plataforma,',24);
m+=txt(20,1075,'identidad_externa y recuperacion_acceso. Suscripción/pagos referencian negocio.',24);
fs.writeFileSync(path.join(out,'modelo-operacion.svg'),svg(1200,1120,m));
const channels=[
 ['canal_whatsapp',['FK negocio_id · V113','identificador del canal · estado']],
 ['evento_whatsapp_entrante',['FK negocio_id / canal_id','idempotencia · cola entrante']],
 ['conversacion',['FK negocio_id / cliente_id opcional','estado · contexto · modo humano']],
 ['mensaje_whatsapp',['FK negocio_id / conversacion_id','outbox · reintentos · entrega']],
 ['operacion_pendiente',['FK negocio / conversación / cliente','nonce · estado · caducidad']],
 ['turno_ia',['FK negocio_id / conversacion_id','estado · reclamación · resultado']],
 ['llamada_ia',['FK negocio_id / turno_id','estado · consumo · límites']],
 ['uso_ia',['FK negocio_id','presupuesto de tokens y coste']],
 ['codigo_vinculo_whatsapp',['FK negocio_id / barbero_id','hash · vigencia · uso único']],
 ['vinculo_whatsapp_profesional',['FK negocio_id / barbero_id','vínculo · acceso revalidado']],
];
let q=txt(40,45,'Modelo de datos V123  Canales y automatización',32,'#145c43',true)+txt(40,78,'10 tablas adicionales. Subsistemas implementados e inactivos en producción.',22);
q=txt(20,45,'Modelo V123  Canales y automatización',34,'#145c43',true)+txt(20,82,'Implementados, sin integración externa activa en producción.',25);
channels.forEach(([name,lines],i)=>{q+=box(20+(i%2)*600,115+Math.floor(i/2)*140,560,120,name,lines,'#f5f5f4');});
q+=txt(20,850,'negocio 1:N canal y conversación · conversación 1:N mensaje, operación y turno',24);
q+=txt(20,890,'Esquema: 28 tablas de aplicación y flyway_schema_history (metadatos).',24);
fs.writeFileSync(path.join(out,'modelo-canales.svg'),svg(1200,930,q));
(async()=>{const b=await chromium.launch();try{const p=await b.newPage({deviceScaleFactor:1});for(const n of ['arquitectura','modelo-operacion','modelo-canales']){await p.goto('file:///'+path.join(out,n+'.svg').replace(/\\/g,'/'));await p.locator('svg').screenshot({path:path.join(out,n+'.png')});}}finally{await b.close();}console.log('3 diagramas, '+tablas.length+' tablas de aplicación.');})().catch(e=>{console.error(e);process.exitCode=1;});
