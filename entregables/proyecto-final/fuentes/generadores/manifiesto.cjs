const {fs,path,raiz}=require('./runtime.cjs');
const crypto=require('crypto');
const dir=path.join(raiz,'entregables/proyecto-final');
const archivos=[];
function walk(p){for(const e of fs.readdirSync(p,{withFileTypes:true})){const f=path.join(p,e.name);if(e.isDirectory())walk(f);else if(e.name!=='SHA256SUMS.txt')archivos.push(f);}}
walk(dir);archivos.push(path.join(raiz,'entregables/informe-final-v2/LEEME.md'));
const datos=archivos.sort().map(f=>({archivo:path.relative(dir,f).replace(/\\/g,'/'),bytes:fs.statSync(f).size,sha256:crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex')}));
fs.writeFileSync(path.join(dir,'SHA256SUMS.txt'),'# SHA-256  bytes  archivo (UTF-8; rutas relativas a proyecto-final)\n'+datos.map(x=>`${x.sha256}  ${x.bytes}  ${x.archivo}`).join('\n')+'\n');
const principales=datos.filter(x=>!x.archivo.includes('fuentes/'));
fs.writeFileSync(path.join(__dirname,'hashes-finales.json'),JSON.stringify({cantidad:datos.length,principales},null,2)+'\n');
console.log(JSON.stringify({cantidad:datos.length,principales},null,2));
