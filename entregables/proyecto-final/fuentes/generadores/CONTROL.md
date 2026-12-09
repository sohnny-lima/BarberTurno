# Control de entrega del Proyecto Final

08/12/2026 · Referencia de medición 6337dce; código publicado c936eb7; operación incorporada desde a002be5 (commit del coordinador). Sin commits ni merge propios.

## Comprobaciones ejecutadas

- Node 24.21.0 con fnm: `node tools/medir-java.mjs`. Java producto 19 182 / 47 028 = 40,79 %. Con pruebas 65 122 / 114 515 = 56,87 %. Salida íntegra en medicion-java.txt.
- Generación DOCX con docx 9.15.3; actualización de índice/guardado/exportación mediante Microsoft Word. PDF final de 30 páginas, sin páginas vacías.
- `node pdf-control.cjs`: texto y PNG de las 30 páginas en el directorio local de control. Revisión visual de índice, numeración, figuras, tablas y páginas modificadas, con iteraciones para ampliar los diagramas.
- `node presentacion.cjs` + `generar-pptx.ps1`: 16 diapositivas, 16 notas, 720 segundos. PowerPoint abrió y exportó las 16 a PNG. Cero desbordes de altura. Revisión visual de todas las diapositivas; demo 210 segundos.
- `node validar-paquete.cjs`: 12/12 controles correctos, incluidas páginas citadas, originales históricos y capturas idénticas a la evidencia versionada.
- `node revisar-secretos.cjs`: cero hallazgos heurísticos en PDF, DOCX, PPTX, notas, metadatos y Markdown. No se leyeron ni compararon secretos privados. La revisión de imágenes es visual, no OCR.
- `node --check` en los 13 scripts JS/CJS finales: correcto. Textos UTF-8 sin BOM, LF general y CRLF de PowerShell, sin espacios finales.
- `git diff --check`: sin salida. No se ejecutó verify ni las suites frontend/E2E: las cifras del informe son las evidencias históricas identificadas por commit, no pruebas reejecutadas para esta entrega.
- Consulta CIM final de solo lectura (con escalación aprobada): sin procesos propios de generación ni Word/PowerPoint abiertos. Los servidores efímeros de PDF.js y los navegadores se cierran en finally.

## Incidencias de herramientas resueltas

- fnm: `Can't create the symlink for multishells … Acceso denegado. (os error 5)`. Escalación automática aprobada; Node 24.21.0 verificado. Sin cambiar ACL, propietario ni configuración.
- Word/PowerPoint COM: `80070005 … E_ACCESSDENIED`. Escalación automática aprobada. Office cerró tras exportar.
- PDF.js/Chromium: `net::ERR_NETWORK_ACCESS_DENIED` a 127.0.0.1. Escalación aprobada exclusivamente para render local; el servidor se retiró al finalizar.
- Poppler del Git del equipo: `Reasignación no válida del archivo DLL del sistema`. Se usó PDF.js para extraer y renderizar el PDF.
- Generador inicial de Markdown: `SyntaxError: missing ) after argument list` por backticks de plantilla; se corrigió y las plantillas finales se conservan como Markdown literal.
- Acceso inicial a metadatos COM: `Object reference not set to an instance of an object`. Se retiró la llamada opcional antes de guardar. No afecta notas ni contenido editable.
- Detector inicial: `Cannot find module 'jszip'`. Se adaptó a fflate 0.8.3 ya disponible; no se descargaron ni instalaron dependencias.
- Consulta de procesos: `El cliente no tenía acceso disponible a un recurso CIM`. Consulta de solo lectura repetida con escalación aprobada, sin procesos propios.
- Búsquedas con comodines no expandidos y un parche con contexto distinto se corrigieron antes de escribir. No afectaron archivos protegidos ni pruebas del producto.

## Límites y hallazgos

Se escribió únicamente en .local/informe-final-proy/, entregables/proyecto-final/ y el LEEME histórico autorizado. No se modificaron los originales V2 ni APF2, código, tareas, requisitos, arquitectura, AGENTS o CLAUDE. No se accedió a coordinación, secretos, Azure o bases; sin push, publicación, servicios contratados, tags, nuevos worktrees ni procesos de aplicación. Los cambios de operación y documentación del coordinador son ajenos a esta generación.

Secciones 10/11: ESTADO FINAL de la evidencia del 08/12 20:35. Se distingue restauración a SQL de restauración completa en base (omitida por credencial inválida) y PITR Azure (sin ensayo). RNF-02 y CP-11 siguen pendientes; piloto e integraciones sin uso real. El script de tareas requiere sesión iniciada (`LogonType Interactive`), además de equipo/red. Doc 36 registra una regla manual permanente del cortafuegos pendiente de retirada por el responsable.

Javadoc: no se añadió ni modificó Java en este encargo.
