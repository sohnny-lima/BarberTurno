const path=require('path'),fs=require('fs');
let raiz=process.env.BT_REPO;
if(!raiz){let p=__dirname;while(path.dirname(p)!==p&&!fs.existsSync(path.join(p,'backend/pom.xml')))p=path.dirname(p);if(!fs.existsSync(path.join(p,'backend/pom.xml')))throw Error('Indique la raíz del repositorio mediante BT_REPO.');raiz=p;}
function dep(nombre){
  const administrado=process.env.BT_DOC_DEPS||'C:/Users/limas/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules';
  if(nombre==='docx'&&fs.existsSync(path.join(administrado,nombre)))return require(path.join(administrado,nombre));
  return require(require.resolve(nombre,{paths:[__dirname,path.join(raiz,'.local/informe-final-v2'),path.join(raiz,'frontend'),administrado]}));
}
module.exports={raiz,dep,fs,path};
