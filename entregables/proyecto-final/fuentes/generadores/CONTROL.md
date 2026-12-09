# Control de la versión corregida del informe final

09/12/2026. Se continúa el DOCX/PDF de 199b; no se rehace el informe desde cero.
Sin commits, ramas ni cambios fuera de las dos carpetas autorizadas.

## Resultado

- PDF de 122 páginas; índice completo actualizado y guardado con Word.
- 34/34 controles documentales: texto, páginas, índice, fechas, matriz y figuras.
- Capítulo final: 89; Anexo A: 121; rangos: 90–96, 97–102, 103–107, 108–113 y 114–118.
- 16 PNG de evidencia con bytes originales, proporción 16:9 y sin recortes.
- 32 facsímiles APF2 y cuerpo APF3 histórico conservados íntegros.
- 122 PNG de control en la carpeta local paginas-199c; revisión visual de portada,
  índice, históricos, capítulo final y anexos. Las hojas de contacto son solo control.
- Código ZIP y tres ZIP personales del responsable con tamaño y SHA-256 intactos.
- README de menos de 40 líneas y fuentes reales de 199b/199c, sin intermediarios grandes.

## Comandos de verificación

`node continuacion-199c.cjs`; `exportar-word-199b.ps1`; `python comprobar-199c.py --registrar-rangos`;
segunda generación/exportación para insertar rangos; `node pdf-control-199c.cjs`;
`python comprobar-199c.py`; `node revisar-secretos.cjs`; `node validar-paquete.cjs`.
Los JSON de control registran los resultados finales. `manifiesto.cjs` regenera SHA256SUMS.
Se comprueban también sintaxis Node/Python, UTF-8 sin BOM y finales de línea, y `git diff --check`.

Entorno: Node 24.21.0; Python 3.12.13; pypdf 6.10.0; Pillow 12.2.0;
docx 9.15.3; PDF.js 4.10.38; Playwright 1.63.0; Word 16.0.20729.20032.

## Incidencias y resolución

- Word COM: `80070005 E_ACCESSDENIED`; escalación autorizada para el documento local.
- Word al sobrescribir el PDF: «No podemos guardar el archivo porque es de solo lectura».
  Se exporta a nombre temporal nuevo y se copia al destino; no se cambian permisos ni ACL.
- Render local: `ERR_NETWORK_ACCESS_DENIED` en 127.0.0.1; escalación autorizada para PDF.js.
  La caché de Chromium se fija por proceso a frontend/tmp/navegadores, sin configuración global.
- `render_docx.py`: `FileNotFoundError: LibreOffice soffice.exe was not found on PATH`.
  Se usa el PDF de Word y PDF.js para el control visual pedido, sin instalar herramientas.
- El primer comprobador produjo 31/34 y 33/34 por el identificador español TDC del índice,
  títulos terminados en dígito y la coincidencia de 7:00 con el horario operativo 07:00.
  Se corrigió el análisis del índice y el límite de palabra; no se cambió ese horario.
- Un comando auxiliar de PowerShell dio ParserError por comillas; se pasó a archivo Python.

## Alcance

No se ejecutan nuevas pruebas del producto en esta corrección, ni se accede a Azure o bases.
Las pruebas y comprobaciones del 08/12 documentadas en capturas se distinguen del cierre del 02/12.
La revisión de secretos es heurística; las imágenes se revisan visualmente, sin OCR.
No se lee coordinación ni credenciales. No hay Java/Javadoc ni cambios de aplicación.
Los procesos propios de Word y Chromium y el servidor efímero se cierran al terminar.
La consulta CIM final, repetida con escalación tras denegación del sandbox, no encontró
procesos propios. Se preservó WINWORD.EXE PID 33228, abierto el 08/12 a las 21:58,
antes de este encargo; no se cerraron procesos ajenos.
