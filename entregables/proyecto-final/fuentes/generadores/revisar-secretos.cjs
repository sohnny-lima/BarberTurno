// Revisión heurística sin leer ni comparar secretos privados; los valores nunca se imprimen.
const {dep,fs,path,raiz}=require('./runtime.cjs');
const {unzipSync}=dep('fflate');
const out=path.join(raiz,'entregables/proyecto-final');
const unescape=s=>s.replace(/&amp;/g,'&').replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&apos;/g,"'");
const textos=[['PDF',fs.readFileSync(path.join(__dirname,'informe-texto.txt'),'utf8')]];
const zip=unzipSync(fs.readFileSync(path.join(out,'BarberIA_Informe_Final.docx')));
let t='';for(const n of Object.keys(zip).filter(x=>/\.xml$/.test(x)))t+=unescape(Buffer.from(zip[n]).toString('utf8').replace(/<[^>]+>/g,' '))+'\n';
textos.push(['DOCX y metadatos',t]);
function walk(p){for(const e of fs.readdirSync(p,{withFileTypes:true})){const f=path.join(p,e.name);if(e.isDirectory())walk(f);else if(/\.(?:md|json|cjs|js|py|ps1|txt|svg)$/.test(e.name))textos.push([path.relative(out,f).replace(/\\/g,'/'),fs.readFileSync(f,'utf8')]);}}
walk(path.join(out,'fuentes'));textos.push(['README.md',fs.readFileSync(path.join(out,'README.md'),'utf8')]);
const reglas=[['clave privada',/-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----/g],['JWT',/\beyJ[A-Za-z0-9_-]{12,}\.[A-Za-z0-9_-]{12,}\.[A-Za-z0-9_-]{12,}\b/g],['credencial en URI',/postgres(?:ql)?:\/\/[^\s/:]+:[^\s@/]+@/gi],['token de acceso',/\b(?:ghp_|github_pat_|sk-ant-|sk-proj-|AKIA)[A-Za-z0-9_-]{15,}\b/g],['secreto asignado',/\b(?:BT_\w*(?:PASSWORD|SECRET|TOKEN|KEY)|password|client_secret)\s*[:=]\s*["']?[A-Za-z0-9+/_!@#.-]{8,}/gi],['dato interno de coordinación',/\b(?:encargo\s+\d+|g18[0-9]|c0[0-2][0-9])\b/gi]];
let fallos=0;
const resultado=textos.map(([label,t])=>{
  const hits=[];
  for(const[n,re]of reglas){re.lastIndex=0;const a=[...t.matchAll(re)];if(a.length){hits.push({regla:n,cantidad:a.length});fallos+=a.length;}}
  const correos=[...new Set(t.match(/[\w.+-]+@[\w.-]+\.[a-z]{2,}/gi)||[])];
  const invalidos=correos.filter(x=>!x.toLowerCase().endsWith('@ejemplo.test'));
  if(invalidos.length){hits.push({regla:'correo fuera de ejemplo.test',cantidad:invalidos.length});fallos+=invalidos.length;}
  return {archivo:label,caracteres:t.length,correosFicticios:correos.length,hallazgos:hits};
});
const r={metodo:'Heurístico sobre todo el texto PDF, OOXML y metadatos DOCX, README y fuentes textuales. Sin lectura ni comparación con secretos privados. Imágenes revisadas visualmente; sin OCR. Código ZIP preservado, sin reescritura.',fallos,resultado};
fs.writeFileSync(path.join(__dirname,'revision-secretos.json'),JSON.stringify(r,null,2)+'\n');
console.log(JSON.stringify({fallos,archivos:resultado.length,hallazgos:resultado.filter(x=>x.hallazgos.length)},null,2));
if(fallos)process.exitCode=1;
