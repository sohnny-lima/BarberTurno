"""Publica solo las fuentes pequeñas utilizadas por la tubería real del informe."""
from pathlib import Path
import json
import shutil

LOCAL=Path(__file__).resolve().parent
ROOT=LOCAL.parent.parent
OUT=ROOT/'entregables/proyecto-final'
DESTINO=OUT/'fuentes/generadores'
DESTINO.mkdir(parents=True,exist_ok=True)
RETIRADOS=['BarberIA_Sustentacion.pptx','Guion_Sustentacion.md','Matriz_Rubrica.md',
 'fuentes/generadores/Guion_Sustentacion.plantilla.md','fuentes/generadores/Matriz_Rubrica.plantilla.md',
 'fuentes/generadores/presentacion.cjs','fuentes/generadores/generar-pptx.ps1','fuentes/generadores/diapositivas.json']
for nombre in RETIRADOS:
    p=(OUT/nombre).resolve()
    if not p.is_relative_to(OUT.resolve()):raise ValueError('Destino fuera de la entrega')
    if p.is_file():p.unlink()
NOMBRES=['continuacion-199b.cjs','continuacion-199c.cjs','contenido.cjs','operacion-final.cjs',
 'lib-docx.js','runtime.cjs','package.json','informe-proy.cjs','documentos-final.cjs',
 'exportar-word-199b.ps1','docx-a-pdf.ps1','diagramas-proy.cjs','pdf-control-199c.cjs',
 'pdf-control.cjs','contactos.cjs','comprobar-199c.py','revisar-secretos.cjs','validar-paquete.cjs',
 'manifiesto.cjs','sincronizar-fuentes-199c.py','README.plantilla.md','estructura-199b.json',
 'estructura-199c.json','estructura.json','rangos-199c.json','medicion-java.txt','CONTROL.md',
 'verificacion-199c.json','verificacion-paquete.json','revision-secretos.json']
for nombre in NOMBRES:
    p=LOCAL/nombre
    if p.exists():
        contenido=p.read_text(encoding='utf-8-sig')
        fin='\r\n' if p.suffix in ('.ps1','.cmd','.bat') else '\n'
        (DESTINO/nombre).write_text(contenido,encoding='utf-8',newline=fin)
for carpeta in ('capturas','diagramas'):
    destino=DESTINO/carpeta
    destino.mkdir(exist_ok=True)
    for p in (LOCAL/carpeta).iterdir():
        if p.is_file() and p.suffix in ('.png','.svg','.json'):shutil.copyfile(p,destino/p.name)
(DESTINO/'LEEME.md').write_text((LOCAL/'LEEME-generadores.md').read_text(encoding='utf-8'),encoding='utf-8',newline='\n')
print(f'Fuentes sincronizadas: {len(NOMBRES)} nombres controlados; 8 retirados; sin intermediarios grandes.')
