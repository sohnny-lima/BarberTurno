// El manifiesto incluye solo esta entrega; los ZIP personales del responsable se omiten.
const {fs,path,raiz}=require('./runtime.cjs');
const crypto=require('crypto');
const dir=path.join(raiz,'entregables/proyecto-final');
const hash=f=>crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex');
const archivos=[];
function walk(p){for(const e of fs.readdirSync(p,{withFileTypes:true})){const f=path.join(p,e.name);if(e.isDirectory())walk(f);else if(e.name!=='SHA256SUMS.txt'&&!(p===dir&&/^BarberIA_Informe_Final.*\.zip$/.test(e.name)))archivos.push(f);}}
walk(dir);
const datos=archivos.sort().map(f=>({archivo:path.relative(dir,f).replace(/\\/g,'/'),bytes:fs.statSync(f).size,sha256:hash(f)}));
fs.writeFileSync(path.join(dir,'SHA256SUMS.txt'),'# SHA-256  archivo (rutas relativas a proyecto-final)\n'+datos.map(x=>`${x.sha256}  ${x.archivo}`).join('\n')+'\n');
const principales=datos.filter(x=>!x.archivo.startsWith('fuentes/'));
fs.writeFileSync(path.join(__dirname,'hashes-finales.json'),JSON.stringify({cantidad:datos.length,principales},null,2)+'\n');
console.log(JSON.stringify({cantidad:datos.length,principales},null,2));
