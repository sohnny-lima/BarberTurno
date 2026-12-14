# Generadores del informe final corregido

Versión del 13/12/2026; sustituye a la del 09/12. Esta es la tubería real
199b/199c del DOCX/PDF corregido y ampliado en las continuaciones 199d/199e, continuada desde los archivos entregados.
Conserva la Parte I histórica; el Anexo A contiene la matriz y sus páginas reales.

## Entorno y entradas

Windows con Microsoft Word, Node 24.21.0 y Python con pypdf y Pillow.
Dependencias Node en `package.json`: docx 9.15.3, pdfjs-dist 4.10.38,
fflate 0.8.3 y @playwright/test 1.63.0. No se distribuye node_modules.
`runtime.cjs` reutiliza las dependencias administradas de este equipo cuando existen;
en otra instalación se pueden instalar en el directorio local de los generadores.
Chromium debe estar instalado para Playwright; se puede indicar su caché mediante
`PLAYWRIGHT_BROWSERS_PATH`. En este equipo está en `frontend/tmp/navegadores`.

Trabaje sobre una copia completa del repositorio. Su raíz se localiza por
`backend/pom.xml`; `BT_REPO` permite indicarla explícitamente. Se necesitan:

- `entregables/apf3/fuentes/generadores/` y sus evidencias originales, solo lectura.
- `entregables/apf2-final/APF2_BarberTurno_Informe_Final.pdf`, solo lectura.
- `docs/v2/pruebas/v2-proy/capturas/` y su `LEEME.md`: las 17 pantallas completas.
- Los documentos versionados de cierre y operación de `docs/v2/`.

Las cuatro imágenes pequeñas de `capturas/` y las figuras de `diagramas/`
son las entradas usadas por 199b. `diagramas-proy.cjs` permite regenerar estas
últimas desde código/migraciones, sin base de datos; no es necesario para reexportar.
Los 32 facsímiles APF2 se generan localmente desde su PDF si faltan; no se distribuyen.
No se copian las capturas completas, páginas renderizadas, textos extraídos,
dependencias ni una copia del generador histórico APF3.

## Secuencia comprobada

1. Copiar estas fuentes y subcarpetas a `.local/informe-final-proy/` en la raíz
   de la copia del repositorio. Ejecutar todo desde ese directorio.
   En este equipo, fijar la caché de Chromium por proceso con PowerShell:
   `$env:PLAYWRIGHT_BROWSERS_PATH = (Resolve-Path '../../frontend/tmp/navegadores').Path`.
2. `node documentos-final.cjs`: genera el README de la entrega, sin escribir históricos.
3. `node continuacion-199c.cjs`: prepara facsímiles si faltan y ejecuta
   `continuacion-199b.cjs`, con las correcciones editoriales ya incorporadas.
   Lee `contenido.cjs`, `operacion-final.cjs`, `lib-docx.js` y las fuentes originales.
4. `./exportar-word-199b.ps1 -Docx <DOCX absoluto> -Pdf <PDF absoluto>`:
   Word actualiza el índice, repagina, guarda el DOCX y exporta el PDF; cierra Office.
5. `python comprobar-199c.py --registrar-rangos`: extrae todas las páginas y calcula
   inicio/fin de los cinco subtítulos, incluidas las figuras, en `rangos-199c.json`.
6. Repetir los pasos 3 y 4 para insertar esos rangos en el Anexo A.
7. `node pdf-control-199c.cjs <PDF absoluto> <local/paginas-199e absoluto> 1.6`:
   extrae texto de todas las páginas y las renderiza a PNG. Admite un quinto argumento,
   por ejemplo `1-4,90-123`, para limitar los PNG; siempre extrae todo el texto.
   Usa solo un servidor efímero en 127.0.0.1 y lo cierra junto con Chromium en finally.
8. Revisar portada, índice y todo el capítulo final, el Anexo A y la página de fuentes.
   `node contactos.cjs <directorio PNG>` ayuda a revisar las hojas de control.
9. `python comprobar-199c.py`: comprueba texto, índice completo, rangos, APF3 histórico,
   facsímiles, bytes originales y proporciones sin recortes de las 17 figuras; cortafuegos depurado, PITR ensayado, publicación del 13/12 y ZIP de f8c7dc8.
10. `python sincronizar-fuentes-199c.py`: copia solo fuentes/datos pequeños a la entrega.
    Retira los ocho archivos excluidos por la decisión del responsable y no toca sus ZIP.
11. `node revisar-secretos.cjs`: revisión heurística del PDF, DOCX/metadatos,
    README y fuentes textuales; sin leer ni comparar secretos privados. La inspección
    visual de imágenes complementa este control; no se ejecuta OCR.
12. `python sincronizar-fuentes-199c.py`; `node manifiesto.cjs`;
    `node validar-paquete.cjs`: actualiza las fuentes del control, genera SHA256SUMS
    y valida estructura e integridad. Volver a sincronizar y generar el manifiesto
    al incorporar `verificacion-paquete.json`; repetir la validación final.

`estructura-199b.json` conserva la estructura de partida; `estructura-199c.json`
y `estructura.json` describen la entrega corregida. `rangos-199c.json` contiene
las páginas comprobadas tras la exportación. Estos JSON no sustituyen el PDF.

## Límites

No hay acceso a Azure, bases ni credenciales en esta regeneración. Las comprobaciones
del 08 y 09/12 fueron realizadas para las capturas y se distinguen de los registros históricos
del 02/12, sin redespliegue ni modificación de datos de producción en esas fechas.
La publicación del 13/12 (70f8a1b, Flyway 124) se toma de `docs/v2/37-v2-ux4-reserva-visual.md`.
`medicion-java.txt` conserva la medición original del 08/12 sobre 6337dce; no se repite.
El ZIP de código se regeneró con `git archive` de f8c7dc8; los ZIP personales del responsable se preservan sin cambios.
`manifiesto.cjs` omite esos ZIP personales y solo incluye archivos de esta entrega.
