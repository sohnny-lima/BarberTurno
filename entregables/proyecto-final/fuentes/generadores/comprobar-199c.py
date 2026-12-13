"""Comprueba texto, índice, paginación y dibujos del DOCX/PDF de la corrección."""
import argparse
import hashlib
import io
import json
import os
import re
import unicodedata
from pathlib import Path
from xml.etree import ElementTree as E
from zipfile import ZipFile
from pypdf import PdfReader
from PIL import Image

LOCAL=Path(__file__).resolve().parent
ROOT=Path(os.environ.get('BT_REPO', LOCAL.parent.parent))
OUT=ROOT/'entregables/proyecto-final'
N={'w':'http://schemas.openxmlformats.org/wordprocessingml/2006/main',
   'a':'http://schemas.openxmlformats.org/drawingml/2006/main',
   'r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships',
   'wp':'http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing'}
norm=lambda s:re.sub(r'\s+','',unicodedata.normalize('NFKC',s)).lower().replace('–','-').replace('−','-')
hashbytes=lambda b:hashlib.sha256(b).hexdigest()
hashfile=lambda f:hashbytes(Path(f).read_bytes())
texto=lambda p:''.join(t.text or '' for t in p.findall('.//w:t',N))

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--registrar-rangos',action='store_true')
    args=parser.parse_args()
    estructura=json.loads((LOCAL/'estructura-199c.json').read_text(encoding='utf-8'))
    reader=PdfReader(OUT/'BarberIA_Informe_Final.pdf')
    paginas=[{'pagina':i+1,'texto':p.extract_text() or '', 'horizontal':float(p.mediabox.width)>float(p.mediabox.height)} for i,p in enumerate(reader.pages)]
    checks=[]
    def ck(nombre,ok):checks.append({'control':nombre,'correcto':bool(ok)})
    def localizar(t,minimo=0):
        return next(p['pagina'] for p in paginas if p['pagina']>minimo and any(norm(linea)==norm(t) for linea in p['texto'].splitlines()))
    final=localizar('Avance final del proyecto',10)
    inicios=[localizar(c,final) for c in estructura['criterios']]
    limites=localizar('Limitaciones y pendientes',inicios[-1])
    rangos=[{'subtitulo':c,'inicio':ini,'fin':(inicios[i+1] if i+1<len(inicios) else limites)-1} for i,(c,ini) in enumerate(zip(estructura['criterios'],inicios))]
    ruta_rangos=LOCAL/'rangos-199c.json'
    if args.registrar_rangos:
        ruta_rangos.write_text(json.dumps({'paginas':len(paginas),'rangos':rangos},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
        print(json.dumps({'paginas':len(paginas),'rangos':rangos},ensure_ascii=False,indent=2))
        return
    ck('PDF sin páginas vacías',all(len(p['texto'])>100 for p in paginas))
    ck('Cinco subtítulos literales en orden',inicios==sorted(inicios) and len(set(inicios))==5)
    ck('Rangos calculados sobre el PDF final',json.loads(ruta_rangos.read_text(encoding='utf-8'))=={'paginas':len(paginas),'rangos':rangos})
    capitulo='\n'.join(p['texto'] for p in paginas if p['pagina']>=final)
    todo='\n'.join(p['texto'] for p in paginas)
    prohibidas=['sin nuevas consultas a Azure ni ejecuciones de pruebas del producto','Para este paquete no se abrió una sesión de Azure','No se ejecutaron esos scripts para elaborar este informe','ninguna corresponde a una nueva ejecución realizada para redactar este informe','El guion adjunto','Las páginas exactas se registran en Matriz_Rubrica.md','fuentes/generadores/capturas-completas/','Los índices README raíz y docs/v2/00 aún citan a3258fc']
    ck('Ocho frases obsoletas retiradas de todo el PDF',all(norm(x) not in norm(todo) for x in prohibidas))
    ck('Sin referencias nuevas a archivos o tiempos retirados',not re.search(r'PPTX|diapositivas?|guion|(?<!\d)7:00|siete minutos',capitulo,re.I))
    ck('Fecha y versión corregidas', '13 de diciembre de 2026' in paginas[0]['texto'] and '13 de diciembre de 2026' in paginas[3]['texto'] and norm('Versión actualizada del 13/12/2026; sustituye a la del 09/12.') in norm(todo))
    ck('Capturas localizadas en el repositorio',norm('docs/v2/pruebas/v2-proy/capturas/') in norm(paginas[-1]['texto']) and 'LEEME.md' in paginas[-1]['texto'])
    anexo=localizar('Anexo A · Matriz de la rúbrica',final)
    ck('Matriz con páginas reales en el Anexo A',all(norm(f"{r['inicio']}–{r['fin']}") in norm(paginas[anexo-1]['texto']) for r in rangos))
    ck('Evaluación oral fuera del informe',norm('Evaluación oral a cargo del docente; no forma parte de este informe') in norm(paginas[anexo-1]['texto']))
    nuevo_texto='\n'.join(p['texto'] for p in paginas if p['pagina']>=localizar('Parte II · Evolución a BarberIA (V2)',10))
    ck('Sin RNF-02 pendiente en contenido vigente', not re.search(r'RNF-02.{0,35}(en observación|sin calcular|sigue en observación)',nuevo_texto,re.I|re.S))
    ck('Sin restauración completa omitida en contenido vigente', not re.search(r'restauración completa.{0,100}omitida',nuevo_texto,re.I|re.S))
    ck('17 figuras declaradas',len(estructura['capturas'])==17)
    ck('Cifras de disponibilidad y método declarado',all(norm(t) in norm(capitulo) for t in ['99,965 %','99,786 %','43 122,5','77,5 min','sin muestra cuenta como caída','UptimeRobot no se consultó']))
    ck('Restauración completa local acreditada',all(norm(t) in norm(capitulo) for t in ['20261208-205012','29 tablas y 47 filas','9,7 s','base temporal eliminada']))
    ck('Diciembre y tarea mensual',all(norm(t) in norm(capitulo) for t in ['01/01/2027','Día 1, 07:30','cuatro tareas']))
    ck('Guarda de producción y revisión independiente',all(norm(t) in norm(capitulo) for t in ['V2-DA-177','49 comprobaciones sin red','cinco hallazgos','falla cerrada']))
    ck('Cortafuegos depurado y salud conservada',all(norm(t) in norm(capitulo) for t in ['09:06','44 de 44','13 app-*','salud siguió en UP','0 sobrantes']))
    ck('PITR Azure ensayado y evidencia textual',all(norm(t) in norm(capitulo) for t in ['7,3, 7,3 y 8,3 min','123|29|0','≈11 min','12,6 min','temporal borrado','V2-DA-178','siete hallazgos','sin captura nueva']))
    ck('Clave de btadmin declarada con alcance temporal',all(norm(t) in norm(capitulo) for t in ['clave disponible de btadmin no era la vigente','aleatoria solo en el temporal','13/12 el responsable restableció la clave']))
    ck('Publicación del 13/12 declarada y sin versión anterior como vigente',all(norm(t) in norm(todo) for t in ['Aplicación publicada 70f8a1b · Flyway 124','14:58:30 parada','4434/4434','d6412ab04f76b9b55276df0be1ef3fc9ac3d36bf1ef10a037716658d084a8203']) and not any(norm(t) in norm(todo) for t in ['publicada sigue en c936eb7','Azure mantiene c936eb7','conserva c936eb7','falta actualizar la registrada','Falta actualizar clave btadmin']))
    ck('Sin PITR ni cortafuegos pendientes en todo el informe',not re.search(r'PITR[^.\n]{0,100}(no ensayado|pendiente|sin ensayar)|(?:falta|pendiente)[^.\n]{0,35}PITR|cortafuegos[^.\n]{0,100}(pendiente|preparad[ao])',todo,re.I))
    ck('Identificadores con guion bajo literales',all(norm(t) in norm(nuevo_texto) for t in ['barberturno_v2_demo','BT_DB_URL','BT_COOKIE_SECURE','APF2_BarberTurno_Informe_Final.pdf']))
    ck('ZIP documentado en 1c987a0',norm('git archive de main en 1c987a0') in norm(todo))
    caps=[]
    for c in estructura['capturas']:
        pg=next(p['pagina'] for p in paginas if p['pagina']>=final and norm(c['archivo']) in norm(p['texto']))
        caps.append({**c,'pagina':pg})
        ck('Captura completa horizontal '+c['archivo'],paginas[pg-1]['horizontal'] and Image.open(ROOT/'docs/v2/pruebas/v2-proy/capturas'/c['archivo']).size==(1920,1080))
    ck('Pies actualizados de 08, 09 y 11 a 04:03',all(c['hora']=='09/12/2026 04:03' and norm('09/12/2026 04:03') in norm(paginas[c['pagina']-1]['texto']) for c in caps if c['archivo'].startswith(('08-','09-','11-'))))
    with ZipFile(OUT/'BarberIA_Informe_Final.docx') as z:
        media={hashbytes(z.read(n)):n for n in z.namelist() if n.startswith('word/media/')}
        hashes={hashfile(ROOT/'docs/v2/pruebas/v2-proy/capturas'/c['archivo']) for c in caps}
        ck('17 PNG completos incrustados con bytes originales',hashes.issubset(media))
        rel=E.fromstring(z.read('word/_rels/document.xml.rels'))
        enlaces={x.attrib['Id']:x.attrib['Target'] for x in rel}
        doc=E.fromstring(z.read('word/document.xml'))
        dibujos=[]
        for dr in doc.findall('.//w:drawing',N):
            blip=dr.find('.//a:blip',N)
            if blip is None:continue
            destino=enlaces.get(blip.attrib.get('{'+N['r']+'}embed'),'')
            if not destino.startswith('media/'):continue
            if hashbytes(z.read('word/'+destino)) not in hashes:continue
            ext=dr.find('.//wp:extent',N)
            recortes=dr.findall('.//a:srcRect',N)
            dibujos.append(abs(int(ext.attrib['cx'])/int(ext.attrib['cy'])-16/9)<0.002 and all(all(int(v)==0 for v in x.attrib.values()) for x in recortes))
        ck('17 dibujos sin recorte ni deformación',len(dibujos)==17 and all(dibujos))
        parrafos=[texto(p) for p in doc.findall('.//w:p',N)]
        nuevo='\n'.join(parrafos)
        toc=[]
        for p in doc.findall('.//w:p',N):
            estilo=p.find('./w:pPr/w:pStyle',N)
            if estilo is None or estilo.attrib.get('{'+N['w']+'}val','').lower() not in ('toc1','toc2','tdc1','tdc2'):continue
            partes=[t.text or '' for t in p.findall('.//w:t',N)]
            if len(partes)>1 and partes[-1].strip().isdigit():
                toc.append({'titulo':''.join(partes[:-1]).strip(),'pagina':int(partes[-1])})
        errores_toc=[t for t in toc if not(1<=t['pagina']<=len(paginas)) or norm(t['titulo']) not in norm(paginas[t['pagina']-1]['texto'])]
        ck('Índice actualizado: todos los títulos en su página',len(toc)>20 and not errores_toc)
        ck('Índice coincide con los cinco inicios',all(any(norm(t['titulo'])==norm(r['subtitulo']) and t['pagina']==r['inicio'] for t in toc) for r in rangos))
    with ZipFile(ROOT/'entregables/apf3/APF3_BarberTurno_Informe.docx') as z:
        original=[texto(p) for p in E.fromstring(z.read('word/document.xml')).findall('.//w:p',N)]
    original=original[original.index('Resumen'):]
    faltantes=[t for t in original if t.strip() and norm(t) not in norm(nuevo)]
    ck('Cuerpo histórico APF3 íntegro',not faltantes)
    ck('32 facsímiles APF2 conservados',len(estructura['paginasAPF2'])==32 and all(hashfile(LOCAL/'apf2-paginas'/f'p{n:02d}.png') in media for n in estructura['paginasAPF2']))
    fuentes_consecutivas=any(a.strip().startswith('Fuentes:') and b.strip().startswith('Fuentes:') for a,b in zip(parrafos,parrafos[1:]))
    ck('Sin líneas Fuentes consecutivas duplicadas',not fuentes_consecutivas)
    with ZipFile(OUT/'codigo/BarberIA-codigo-fuente.zip') as codigo_zip:
        ck('ZIP original del commit aprobado',codigo_zip.comment.decode()=='1c987a0ded5c1f300ff7100bbc0251b0cc40a002' and hashfile(OUT/'codigo/BarberIA-codigo-fuente.zip')=='303d88a91571a2f00b019bdc400a4284e4b1dac27e5a581884f0963a772a4f3a')
    pngs=LOCAL/'paginas-ux4'
    ck('PNG de todo el capítulo final y anexos',all((pngs/f'p{n:02d}.png').exists() for n in range(final,len(paginas)+1)))
    ck('PNG de portada e índice',(pngs/'p01.png').exists() and (pngs/'p02.png').exists())
    # La línea base local se toma al comenzar esta continuación; el ZIP ya fue actualizado por el responsable.
    baseline=LOCAL/'baseline-199e.json'
    if baseline.exists():ck('Código y ZIP personales intactos',all(hashfile(ROOT/f)==v['sha256'] and (ROOT/f).stat().st_size==v['bytes'] for f,v in json.loads(baseline.read_text(encoding='utf-8')).items()))
    resultado={'fecha':'13/12/2026','correctos':sum(c['correcto'] for c in checks),'total':len(checks),'paginas':len(paginas),'capituloFinal':final,'anexoA':anexo,'rangos':rangos,'capturas':caps,'checks':checks,'indice':toc,'erroresIndice':errores_toc,'parrafosAPF3Ausentes':faltantes}
    (LOCAL/'verificacion-199c.json').write_text(json.dumps(resultado,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    (LOCAL/'pdf-indice-199c.json').write_text(json.dumps(paginas,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    (LOCAL/'informe-texto.txt').write_text(todo,encoding='utf-8')
    print(json.dumps({k:resultado[k] for k in ('correctos','total','paginas','capituloFinal','anexoA','rangos','erroresIndice','parrafosAPF3Ausentes')},ensure_ascii=False,indent=2))
    for c in checks:
        if not c['correcto']:print('FALLO:',c['control'])
    raise SystemExit(0 if all(c['correcto'] for c in checks) else 1)

if __name__=='__main__':main()
