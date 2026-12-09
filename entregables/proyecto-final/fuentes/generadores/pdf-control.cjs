// Entrada compatible con la extracción/render de la versión corregida.
const {controlPdf}=require('./pdf-control-199c.cjs');
controlPdf({pdf:process.argv[2],out:process.argv[3],scale:+(process.argv[4]||1.6)}).catch(e=>{console.error(e);process.exitCode=1;});
