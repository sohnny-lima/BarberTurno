const path = require('path');
const fs = require('fs');
let raiz = process.env.BT_REPO;
if (!raiz) {
  let p = __dirname;
  while (path.dirname(p) !== p && !fs.existsSync(path.join(p, 'backend/pom.xml'))) p = path.dirname(p);
  raiz = fs.existsSync(path.join(p, 'backend/pom.xml')) ? p : path.resolve(__dirname, '../..');
}
function dep(nombre) {
  try { return require(nombre); } catch {}
  return require(require.resolve(nombre, { paths: [path.join(raiz, '.local/informe-final-v2'), path.join(raiz, 'frontend')] }));
}
module.exports = { raiz, dep, fs, path };
