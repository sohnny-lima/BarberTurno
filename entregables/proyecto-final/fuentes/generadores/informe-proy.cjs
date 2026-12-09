const {raiz,fs,path}=require('./runtime.cjs');
const L=require('./lib-docx.js');
const {d,p,h1,h2,tabla,figura,figuraFila,codigo,FUENTE,VERDE,GRIS}=L;
const {Document,Packer,Paragraph,TextRun,Header,Footer,PageNumber,TableOfContents,AlignmentType,LevelFormat}=d;
const C=require('./contenido.cjs');
const O=require('./operacion-final.cjs');
const paginas=[...C.paginas]; paginas.splice(C.indiceOperacion,0,...O.paginas);
const out=process.argv[2]||path.join(raiz,'entregables/proyecto-final/BarberIA_Informe_Final.docx');
const bloques=[];const add=(...xs)=>bloques.push(...xs.flat());
const centro=(t,size=24,bold=false,after=140,before=0,color='14231D')=>new Paragraph({alignment:AlignmentType.CENTER,spacing:{after,before},children:[new TextRun({text:t,font:FUENTE,size,bold,color})]});
add(centro('UNIVERSIDAD TECNOLÓGICA DEL PERÚ',26,false,100,400),centro('Facultad de Ingeniería',24,false,40),centro('Carrera de Ingeniería de Software',24,false,850),
 new Paragraph({style:'Title',alignment:AlignmentType.CENTER,spacing:{after:100},children:[new TextRun({text:'BarberIA',size:64,bold:true,color:VERDE})]}),
 centro('Plataforma de reservas y gestión para barberías',27,false,600),centro('Informe Final del Proyecto',34,true,110),centro('AC-S18-PROY · Rúbrica SI53-PROY-2026A',23,false,650),
 centro('Estudiante',22,false,25),centro('Sohnny Walter Lima Infanzón',24,true,260),centro('Integrador I: Sistemas Software · Sección 20058',22,false,260),
 centro('Docente',22,false,25),centro('Mg. Ing. Juan Barahona Sánchez',24,false,300),centro('08 de diciembre de 2026',22,false,80),centro('Producción c936eb7 · Flyway 123',20,false,80,0,GRIS),centro('Repositorio de referencia 6337dce',20,false,260,0,GRIS),centro('Ayacucho · Perú · 2026',22));
add(new Paragraph({pageBreakBefore:true,spacing:{after:200},children:[new TextRun({text:'Índice',size:38,color:VERDE,bold:true})]}),new TableOfContents('Contenido',{hyperlink:true,headingStyleRange:'1-1'}));
const render=x=>{
 if(x.tipo==='p') return p(x.t);
 if(x.tipo==='h2')return h2(x.t);
 if(x.tipo==='tabla')return tabla(x.cab,x.filas,x.pesos);
 if(x.tipo==='codigo')return codigo(x.t);
 if(x.tipo==='fuente')return p(x.t,{align:AlignmentType.LEFT,run:{size:17,color:GRIS},before:70,after:30});
 if(x.tipo==='figura')return figura(path.join(__dirname,'diagramas',x.n+'.png'),x.pie,16,x.alto);
 if(x.tipo==='fila')return figuraFila(x.n.map(n=>path.join(__dirname,'capturas',n+'.png')),x.pie,x.alto);
 throw Error('Bloque desconocido '+x.tipo);
};
paginas.forEach(pg=>{add(h1(pg.titulo));pg.bloques.forEach(x=>add(render(x)));});
const matriz=[
 ['Pruebas y seguridad (2)','§§7–8','Verify 4372, focal 74, unitarias 899, E2E 136, controles negativos y observaciones corregidas.','CP-11 0/5; sin pentest externo acreditado.'],
 ['Despliegue (2)','§9','Maven -Pcon-frontend, jar único, App Service y base, respaldo, reversión y 27 comprobaciones.','Estado citado de registros, sin inspección nueva.'],
 ['Monitoreo (5)','§10','ECS real, health, UptimeRobot, Azure Monitor 30 días, umbrales y plan. Salud automática 20:30.','RNF-02 en observación. Métricas de 30 días incluyen versiones y ventanas de despliegue.'],
 ['Mantenimiento (5)','§11','@Scheduled y tres tareas Windows resultado 0; respaldo programado verificado a SQL.','No se ensayó restauración completa en base por credencial local inválida ni PITR en Azure.'],
 ['Construcción (4)','§§3–5, 12–14','Alcance, patrones/librerías, Git/CI, trazabilidad, Java medido y autoría declarada.','Piloto real e integraciones externas no activos.'],
 ['Sustentación (2)','Guion y PPTX','16 diapositivas con notas, 12 min y demo local 3:30; preguntas con código.','Desempeño oral por validar durante la defensa.'],
];
add(h1('Anexo A Matriz de la rúbrica'),p('La autoevaluación señala evidencia y brechas. Los puntos son pesos de la rúbrica y no una calificación prevista. La matriz externa añade archivos, commits y páginas comprobadas tras exportar.'),tabla(['Criterio','Sección','Evidencia','Brecha'],matriz,[22,12,36,30]));
const referencias=[
 ['E1','docs/v2/35-cierre-primera-version.md','Cierre, decisiones 172/173, código c936eb7 y publicación 02/12.'],
 ['E2','docs/pruebas/v2-cierre-196.md','Focal 250 y verify 4372, alcance temporal y commits.'],
 ['E3','docs/v2/pruebas/v2-cierre/README.md y capturas/resumen.json','Unitarias 899, E2E 136 y 91 capturas del jar definitivo.'],
 ['E4','docs/v2/pruebas/v2-ux3/README.md','Funciones V123, aislamiento y prueba de humo publicada.'],
 ['E5','docs/v2/pruebas/v2-saas/README.md','Seguridad de piloto, limitador y restauración por negocio.'],
 ['E6','backend/pom.xml y .github/workflows/ci.yml','Librerías, Maven, cobertura/doclint y configuración CI.'],
 ['E7','backend/src/main/resources/db/migration/','V1 y V100–V123, permisos, claves, RLS y EXCLUDE.'],
 ['E8','docs/despliegue.md y docs/p-03-alojamiento.md §12','Servidor, TLS, health, UptimeRobot, PITR y RNF-02.'],
 ['E9','docs/pruebas/recuperacion.md; carga/carga-t-43.json; cp11-sesiones.md','Ensayos históricos V1 y pendientes humanos.'],
 ['E10','docs/v2/21-v2-consolidacion.md y 22-v2-uso-real.md','Consolidación, preservación V1 y retiro de demostración.'],
 ['E11','fuentes/generadores/medicion-java.txt','Medición nueva 08/12/2026, HEAD 6337dce y Node 24.21.0.'],
 ['E12','docs/v2/36-monitoreo-mantenimiento.md y pruebas/v2-proy/README.md','Plan, ECS, métricas y tareas. ESTADO: FINAL, 08/12 20:35; operación commit a002be5.'],
];
add(h1('Referencias y localización de evidencias'),tabla(['Clave','Fuente del repositorio','Uso'],referencias,[10,49,41]),
 p('Repositorio: https://github.com/sohnny-lima/BarberTurno',{align:AlignmentType.LEFT}),p('Producción: https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net',{align:AlignmentType.LEFT}),
 p('Las rutas se resuelven desde la raíz del repositorio. Los hashes abreviados se amplían con git show. Las capturas son evidencia local ficticia del cierre. No se copian datos privados ni archivos operativos de respaldo a la entrega.',{run:{size:20}}));
const doc=new Document({creator:'Sohnny Walter Lima Infanzón',title:'BarberIA Informe Final del Proyecto',description:'AC-S18-PROY · SI53-PROY-2026A',
 styles:{default:{document:{run:{font:FUENTE,size:22}}},paragraphStyles:[
 {id:'Title',name:'Title',basedOn:'Normal',run:{font:FUENTE,size:64,color:VERDE,bold:true}},
 {id:'Heading1',name:'Heading 1',basedOn:'Normal',next:'Normal',quickFormat:true,run:{size:33,bold:true,color:VERDE,font:FUENTE},paragraph:{spacing:{before:80,after:180},outlineLevel:0,keepNext:true}},
 {id:'Heading2',name:'Heading 2',basedOn:'Normal',next:'Normal',quickFormat:true,run:{size:25,bold:true,color:'1E2B26',font:FUENTE},paragraph:{spacing:{before:180,after:100},outlineLevel:1,keepNext:true}},
 {id:'TOC1',name:'toc 1',basedOn:'Normal',next:'Normal',run:{size:18},paragraph:{spacing:{before:0,after:0}}},
 ]},numbering:{config:[{reference:'vinetas',levels:[{level:0,format:LevelFormat.BULLET,text:'•',alignment:AlignmentType.LEFT,style:{paragraph:{indent:{left:540,hanging:270}}}}]},{reference:'numeros',levels:[{level:0,format:LevelFormat.DECIMAL,text:'%1.',alignment:AlignmentType.LEFT,style:{paragraph:{indent:{left:540,hanging:300}}}}]}]},
 sections:[{properties:{titlePage:true,page:{size:{width:11906,height:16838},margin:{top:1150,bottom:1100,left:1440,right:1440,header:550,footer:550}}},
 headers:{default:new Header({children:[new Paragraph({alignment:AlignmentType.RIGHT,children:[new TextRun({text:'INTEGRADOR I   ·   BARBERIA   ·   PROYECTO FINAL',size:16,color:GRIS})]})]})},
 footers:{default:new Footer({children:[new Paragraph({alignment:AlignmentType.RIGHT,children:[new TextRun({text:'BarberIA · ',size:16,color:GRIS}),new TextRun({children:[PageNumber.CURRENT],size:18})]})]})},children:bloques}]
});
Packer.toBuffer(doc).then(b=>{fs.writeFileSync(out,b);fs.writeFileSync(path.join(__dirname,'estructura.json'),JSON.stringify({estadoOperacion:O.estado,paginas:paginas.map((x,i)=>({paginaPrevista:i+3,titulo:x.titulo})),matriz,referencias},null,2)+'\n');console.log('DOCX '+b.length+' B; páginas editoriales '+(paginas.length+4)+'; operación final: '+O.estado.final);});
