// Extrae todas las páginas y renderiza una selección. Solo sirve archivos locales.
const {dep,fs,path,raiz}=require('./runtime.cjs');
const http=require('http');
process.env.PLAYWRIGHT_BROWSERS_PATH=process.env.PLAYWRIGHT_BROWSERS_PATH||path.join(raiz,'frontend/tmp/navegadores');
async function controlPdf({pdf,out,scale=1.6,seleccion=null}){
  const {chromium}=dep('@playwright/test');
  const base=path.dirname(require.resolve('pdfjs-dist/legacy/build/pdf.mjs',{paths:[__dirname,path.join(raiz,'.local/informe-final-v2'),path.join(raiz,'frontend')]}));
  fs.mkdirSync(out,{recursive:true});
  let srv,b;
  try{
    srv=http.createServer((q,r)=>{
      if(q.url==='/doc.pdf'){r.setHeader('Content-Type','application/pdf');return r.end(fs.readFileSync(pdf));}
      const f=path.join(base,path.basename(q.url));
      if(q.url.endsWith('.mjs')&&fs.existsSync(f)){r.setHeader('Content-Type','text/javascript');return r.end(fs.readFileSync(f));}
      r.setHeader('Content-Type','text/html');r.end('<html><body style="margin:0;background:white"><canvas id="c"></canvas></body></html>');
    });
    await new Promise(res=>srv.listen(0,'127.0.0.1',res));
    b=await chromium.launch();
    const p=await b.newPage();
    await p.goto(`http://127.0.0.1:${srv.address().port}/`);
    const n=await p.evaluate(async()=>{const lib=await import('/pdf.mjs');lib.GlobalWorkerOptions.workerSrc='/pdf.worker.mjs';window.doc=await lib.getDocument('/doc.pdf').promise;return window.doc.numPages;});
    const pages=[];
    for(let i=1;i<=n;i++){
      const render=!seleccion||seleccion.includes(i);
      const data=await p.evaluate(async({i,scale,render})=>{
        const pg=await window.doc.getPage(i),vp=pg.getViewport({scale}),tx=await pg.getTextContent();
        if(render){const c=document.getElementById('c');c.width=vp.width;c.height=vp.height;await pg.render({canvasContext:c.getContext('2d'),viewport:vp}).promise;}
        return {pagina:i,w:vp.width,h:vp.height,texto:tx.items.map(x=>x.str+(x.hasEOL?'\n':' ')).join(''),items:tx.items.map(x=>({t:x.str,x:x.transform[4],y:x.transform[5],w:x.width,h:x.height}))};
      },{i,scale,render});
      if(render){await p.setViewportSize({width:Math.ceil(data.w),height:Math.ceil(data.h)});await p.locator('#c').screenshot({path:path.join(out,'p'+String(i).padStart(2,'0')+'.png')});}
      pages.push(data);
    }
    fs.writeFileSync(path.join(out,'paginas-texto.json'),JSON.stringify(pages,null,2)+'\n');
    fs.writeFileSync(path.join(out,'informe-texto.txt'),pages.map(x=>'PÁGINA '+x.pagina+'\n'+x.texto).join('\n\f\n'));
    console.log(n+' páginas extraídas; '+pages.filter(x=>!seleccion||seleccion.includes(x.pagina)).length+' PNG de control.');
    return pages;
  }finally{if(b)await b.close();if(srv)await new Promise(res=>srv.close(res));}
}
module.exports={controlPdf};
if(require.main===module){
  const seleccion=process.argv[5]?process.argv[5].split(',').flatMap(x=>{const[a,b]=x.split('-').map(Number);return b?Array.from({length:b-a+1},(_,i)=>i+a):[a];}):null;
  controlPdf({pdf:process.argv[2]||path.join(raiz,'entregables/proyecto-final/BarberIA_Informe_Final.pdf'),out:process.argv[3]||path.join(__dirname,'paginas-199c'),scale:+(process.argv[4]||1.6),seleccion}).catch(e=>{console.error(e);process.exitCode=1;});
}
