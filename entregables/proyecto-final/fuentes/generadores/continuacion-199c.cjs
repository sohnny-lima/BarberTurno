// Continúa la tubería 199b con las correcciones del 09/12/2026.
const {fs,path,raiz}=require('./runtime.cjs');
const {controlPdf}=require('./pdf-control-199c.cjs');
(async()=>{
  const paginas=[5,...Array.from({length:19},(_,i)=>i+10),31,32,33,37,38,39,40,41,42,43,46,47];
  const destino=path.join(__dirname,'apf2-paginas');
  if(paginas.some(n=>!fs.existsSync(path.join(destino,'p'+String(n).padStart(2,'0')+'.png')))){
    await controlPdf({pdf:path.join(raiz,'entregables/apf2-final/APF2_BarberTurno_Informe_Final.pdf'),out:destino,scale:1.6,seleccion:paginas});
  }
  require('./continuacion-199b.cjs');
})().catch(e=>{console.error(e);process.exitCode=1;});
