// Solo reproduce documentación de esta entrega; no escribe en entregas históricas.
const {fs,path,raiz}=require('./runtime.cjs');
fs.copyFileSync(path.join(__dirname,'README.plantilla.md'),path.join(raiz,'entregables/proyecto-final/README.md'));
console.log('README de la versión corregida generado.');
