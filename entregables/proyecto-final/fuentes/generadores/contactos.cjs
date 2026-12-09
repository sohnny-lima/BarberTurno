const {dep,fs,path,raiz}=require('./runtime.cjs');
process.env.PLAYWRIGHT_BROWSERS_PATH=path.join(raiz,'frontend/tmp/navegadores');
const {chromium}=dep('@playwright/test');
const dir=process.argv[2]||path.join(__dirname,'paginas');
const patron=process.argv[3]||'^p\\d+\\.png$';
const cols=+(process.argv[4]||2);const porHoja=+(process.argv[5]||4);
(async()=>{const b=await chromium.launch();try{const p=await b.newPage({viewport:{width:1600,height:900}});const imgs=fs.readdirSync(dir).filter(x=>new RegExp(patron).test(x)).sort();for(let i=0;i<imgs.length;i+=porHoja){const group=imgs.slice(i,i+porHoja);await p.setContent(`<body style="margin:0;padding:10px;background:#888;display:grid;grid-template-columns:repeat(${cols},1fr);gap:10px">${group.map(n=>`<div style="font:20px Arial;color:white">${n}<img style="display:block;width:100%" src="data:image/png;base64,${fs.readFileSync(path.join(dir,n)).toString('base64')}"></div>`).join('')}</body>`);await p.screenshot({path:path.join(dir,`control-${String(i/porHoja+1).padStart(2,'0')}.png`),fullPage:true});}console.log(imgs.length+' imágenes, '+Math.ceil(imgs.length/porHoja)+' hojas de control.');}finally{await b.close();}})().catch(e=>{console.error(e);process.exitCode=1;});
