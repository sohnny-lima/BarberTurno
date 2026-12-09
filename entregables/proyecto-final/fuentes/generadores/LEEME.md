# Generadores del Proyecto Final

Fuentes locales del informe y la sustentación, sin dependencias instaladas. Se adaptaron las utilidades de formato del informe V2 y el estilo verde del modelo APF3; sus originales se preservaron.

## Entorno

Node 24.21.0, Microsoft Word y PowerPoint de escritorio en Windows. Dependencias del `package.json`: docx 9.15.3, pdfjs-dist 4.10.38, fflate 0.8.3 y Playwright 1.63.0. En el equipo del proyecto se reutilizan de forma de solo lectura las dependencias existentes. No se incluyen `node_modules`.

Los scripts localizan la raíz por `backend/pom.xml`. `BT_REPO` permite señalar otra copia del repositorio. La ejecución debe hacerse sobre la versión del contenido identificada en README, con la evidencia V2-PROY `ESTADO: FINAL`. El contenido operativo fue preparado desde doc 36 y su evidencia del 08/12/2026, 20:35 Lima; el código publicado es c936eb7 y el árbol de referencia 6337dce. La operación quedó versionada en a002be5 durante la elaboración.

## Secuencia

1. Copiar este directorio completo a `.local/informe-final-proy/`, conservando sus subcarpetas. Preparar las dependencias de Node si no existen. La caché de navegadores de este equipo está en `frontend/tmp/navegadores`.
2. `node diagramas-proy.cjs`: regenera SVG y PNG técnicos y el inventario desde las migraciones V1/V100–V123. No consulta una base.
3. `node informe-proy.cjs`: genera el DOCX en `entregables/proyecto-final/` a partir de `contenido.cjs`, `operacion-final.cjs` y `lib-docx.js`.
4. `docx-a-pdf.ps1 -Docx <ruta absoluta DOCX> -Pdf <ruta absoluta PDF>`: Word actualiza el índice y guarda el mismo DOCX antes de exportarlo. Cierra su aplicación al terminar.
5. `node presentacion.cjs` y `generar-pptx.ps1 -Datos <diapositivas.json absoluto> -Salida <pptx absoluto> -Control <directorio PNG>`: presentación nativa editable, 16 notas, comprobación de altura de texto y exportación con PowerPoint.
6. `node documentos-final.cjs`: reproduce README, guion y matriz desde sus plantillas finales. El LEEME histórico conserva los hashes calculados sobre los archivos originales.
7. `node pdf-control.cjs <pdf> <dir PNG> 1.35`: extrae texto por página y renderiza el PDF. Usa un servidor HTTP efímero solo en 127.0.0.1 para PDF.js; lo cierra al terminar.
8. `node contactos.cjs <dir PNG>`: hojas de revisión. Revisar también páginas completas, índice, figuras, tablas, márgenes y numeración.
9. `node revisar-secretos.cjs`: revisión heurística del texto PDF, OOXML del DOCX/PPTX, notas, metadatos y Markdown. No lee archivos privados ni compara contra secretos reales. Revisar imágenes por separado.
10. `node validar-paquete.cjs`: comprueba estructura, tiempos, páginas y notas. Regenerar los hashes tras cualquier cambio y comprobar las páginas de la matriz.

## Datos y límites

Las cuatro imágenes de `capturas/` son copias exactas de `docs/v2/pruebas/v2-cierre/capturas/`, build 4eb58ea integrado en c936eb7, con datos locales ficticios. No hay capturas nuevas de producción. `diagramas/` contiene las figuras técnicas y sus fuentes SVG. `medicion-java.txt` es la salida íntegra de `node tools/medir-java.mjs` con Node 24.21.0, 08/12/2026, HEAD 6337dce.

Los generadores no arrancan el producto, no ejecutan pruebas contra PostgreSQL, no acceden a Azure ni ejecutan scripts operativos. No incluyen respaldos, cuentas ni credenciales. Word y PowerPoint pueden requerir autorización del entorno para COM. `revision-secretos.json` y `verificacion-paquete.json` recogen los controles de esta entrega.
