// Revisión heurística sin leer secretos de ningún directorio. No compara con valores privados.
const {dep,fs,path,raiz}=require('./runtime.cjs');
const {unzipSync}=dep('fflate');
const out=path.join(raiz,'entregables/proyecto-final');
const unescape=s=>s.replace(/&amp;/g,'&').replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&apos;/g,"'");
(async()=>{
 const textos=[['PDF',fs.readFileSync(path.join(__dirname,'informe-texto.txt'),'utf8')]];
 for(const [f,label,pat] of [['BarberIA_Informe_Final.docx','DOCX y metadatos',/\.xml$/],['BarberIA_Sustentacion.pptx','PPTX, notas y metadatos',/\.xml$/]]){
  const zip=unzipSync(fs.readFileSync(path.join(out,f)));let t='';for(const n of Object.keys(zip).filter(x=>pat.test(x)))t+=unescape(Buffer.from(zip[n]).toString('utf8').replace(/<[^>]+>/g,' '))+'\n';textos.push([label,t]);
 }
 for(const n of ['README.md','Matriz_Rubrica.md','Guion_Sustentacion.md'])if(fs.existsSync(path.join(out,n)))textos.push([n,fs.readFileSync(path.join(out,n),'utf8')]);
 const reglas=[['clave privada',/-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----/g],['JWT',/\beyJ[A-Za-z0-9_-]{12,}\.[A-Za-z0-9_-]{12,}\.[A-Za-z0-9_-]{12,}\b/g],['credencial en URI',/postgres(?:ql)?:\/\/[^\s/:]+:[^\s@/]+@/gi],['token de acceso',/\b(?:ghp_|github_pat_|sk-ant-|sk-proj-|AKIA)[A-Za-z0-9_-]{15,}\b/g],['secreto asignado',/\b(?:BT_\w*(?:PASSWORD|SECRET|TOKEN|KEY)|password|client_secret)\s*[:=]\s*["']?[A-Za-z0-9+/_!@#.-]{8,}/gi],['dato interno de coordinación',/\b(?:encargo\s+\d+|g18[0-9]|c0[0-2][0-9])\b/gi]];
 const resultado=[];let fallos=0;
 for(const [label,t]of textos){const hits=[];for(const[n,re]of reglas){re.lastIndex=0;const a=[...t.matchAll(re)];if(a.length){hits.push({regla:n,cantidad:a.length});fallos+=a.length;}}
 const correos=[...new Set(t.match(/[\w.+-]+@[\w.-]+\.[a-z]{2,}/gi)||[])];const invalidos=correos.filter(x=>!x.toLowerCase().endsWith('@ejemplo.test'));if(invalidos.length){hits.push({regla:'correo fuera de ejemplo.test',cantidad:invalidos.length});fallos+=invalidos.length;}
 resultado.push({archivo:label,caracteres:t.length,correosFicticios:correos.length,hallazgos:hits});}
 const zip=unzipSync(fs.readFileSync(path.join(out,'BarberIA_Sustentacion.pptx')));
 const slides=Object.keys(zip).filter(x=>/^ppt\/slides\/slide\d+\.xml$/.test(x)).length;
 const notas=Object.keys(zip).filter(x=>/^ppt\/notesSlides\/notesSlide\d+\.xml$/.test(x)).length;
 const r={metodo:'Heurístico sobre texto PDF, OOXML de DOCX/PPTX y notas y Markdown. Sin lectura ni comparación con secretos privados. La revisión visual cubre imágenes.',fallos,slides,notas,resultado};
 fs.writeFileSync(path.join(__dirname,'revision-secretos.json'),JSON.stringify(r,null,2)+'\n');console.log(JSON.stringify(r,null,2));if(fallos)process.exitCode=1;
})().catch(e=>{console.error(e);process.exitCode=1;});
