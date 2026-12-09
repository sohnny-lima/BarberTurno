# Control de la revisión ampliada del 09/12/2026

Estado: Hecha, sin integrar. Continuación 199d desde el DOCX/PDF de 122 páginas
entregado en 199c. Rama autorizada: `tarea/V2-PROY-informe-09dic`.
Solo se versiona `entregables/proyecto-final/`; sin push ni merge.

## Cambios y resultado

- DOCX regenerado desde las fuentes existentes; PDF de 124 páginas exportado
  con Microsoft Word, índice actualizado y documento guardado.
- Noviembre cumple RNF-02 ≥99 % con el método declarado: 99,965 % fuera de
  mantenimiento (15 / 43 122,5 min) y 99,786 % en el peor caso
  (92,5 / 43 200 min), mantenimiento 77,5 min. Se declaran PT5M, ausencia
  como caída, 11/11 estimado, registro del 30/11 y UptimeRobot sin consultar.
  Diciembre se conciliará el 01/01/2027; tarea mensual instalada, resultado 0.
- Restauración completa local del respaldo 20261208-205012: 29 tablas,
  47 filas y 9,7 s; base temporal eliminada. Se actualizan Mantenimiento,
  Limitaciones, Conclusiones y Anexo A; permanece pendiente PITR en Azure.
- V2-DA-177: guarda de falla cerrada en cinco scripts, 49 comprobaciones
  sin red y rechazo real de solo lectura; cinco hallazgos de Gemini corregidos.
- Cortafuegos actualizado también en Pruebas: 57 reglas, 44 sobrantes
  (manual de octubre y 43 demo-v2-*); retirada con respaldo preparada,
  pendiente de ejecución por el responsable.
- 17 figuras del capítulo final, todas horizontales y al ancho útil;
  PNG con bytes originales, sin recorte ni deformación. Pies 08/09/11:
  09/12/2026 04:03, fuente c0ed630; se conserva 6185148 en las anteriores.
- Página 4: «Versión corregida y ampliada del 09/12/2026; sustituye a la del 08/12».
- Rangos: Pruebas 90–96; Despliegue 97–102; Monitoreo 103–109;
  Mantenimiento 110–115; Construcción 116–120. Anexo A en 123; fuentes en 124.

## Verificación reproducible

Se mantiene la ruta 199b/199c indicada en LEEME; sus nombres no cambian.
`node documentos-final.cjs`; `node continuacion-199c.cjs`;
`./exportar-word-199b.ps1 -Docx <absoluto> -Pdf <absoluto>`;
`python comprobar-199c.py --registrar-rangos`; segunda generación/exportación;
`node pdf-control-199c.cjs <PDF> <local/paginas-199d> 1.6`;
`python comprobar-199c.py`; `python sincronizar-fuentes-199c.py`;
`node revisar-secretos.cjs`; `node manifiesto.cjs`; `node validar-paquete.cjs`.
Sincronizar los JSON finales, regenerar el manifiesto y volver a validar.

- 44/44 controles documentales; índice sin discrepancias, cinco subtítulos
  en orden, matriz comprobada y ninguna brecha obsoleta en el contenido vigente.
- 32 facsímiles APF2 y cuerpo histórico APF3 íntegros. Las páginas 5–88
  conservan su texto; entre las primeras 88 solo cambian portada, índice y página 4.
- 124 PNG de revisión local; inspección del conjunto y de las páginas modificadas
  a tamaño completo, incluidas las tres capturas nuevas o sustituidas.
- Revisión heurística de secretos: 0 hallazgos en PDF, OOXML y metadatos,
  README y fuentes; revisión visual de imágenes, sin OCR ni lectura de secretos.
- Validación del paquete: 12/12; manifiesto comprobado contra los bytes finales.
- ZIP del código: 3 557 288 bytes, SHA-256
  f9ee97ec75f9d0cd641f9ac5c2c7423e6313580cd0af084a8c5952ea4f9b8053.
  Los tres ZIP personales sin seguimiento también mantienen tamaño y SHA-256.
- Sintaxis Node/Python, UTF-8 sin BOM, LF y CRLF de PowerShell y diff --check.
- No se ejecutan pruebas del producto: solo cambian informe y generadores.
  Java/Javadoc añadido: ninguno. No cambia el arranque de la aplicación.

Entorno: Node 24.21.0 (fnm, ejecutable de instalación explícito tras verificarlo),
Python administrado 3.12.13, pypdf 6.10.0, Pillow 12.2.0,
Word 16.0.20729.20032; dependencias existentes, sin instalaciones nuevas.

## Incidencias resueltas

```text
Word COM: 80070005 Acceso denegado (E_ACCESSDENIED).
fnm: Can't create the symlink for multishells; Acceso denegado (os error 5).
Playwright: Executable doesn't exist at D:\Caches\ms-playwright\...
PDF.js: net::ERR_NETWORK_ACCESS_DENIED at http://127.0.0.1:.../
Primer control: 43/44; FALLO: PNG de todo el capítulo final y anexos.
Salida exploratoria Python: UnicodeEncodeError al imprimir una flecha con cp1252.
CIM: El cliente no tenía acceso disponible a un recurso CIM.
Git: fatal: Unable to create '.git/index.lock': Permission denied.
```

Word y fnm se repitieron con escalación autorizada. Git necesitó también
escalación para escribir el índice y crear el commit; no se cambiaron ACL,
propietarios ni configuración. Primera generación con el runtime administrado
24.14.0; regeneración final con el Node 24.21.0 exigido.
Chromium usa PLAYWRIGHT_BROWSERS_PATH por proceso (frontend/tmp/navegadores).
La renderización local necesitó escalación; no consulta servicios externos.
El control de PNG pasó tras renderizar y apuntar a paginas-199d. La salida
exploratoria se repitió escapando Unicode; ningún archivo perdió su codificación.
Se agrupa la tabla de disponibilidad en una página y se eliminan las marcas
Markdown de los pies. No se alteran estilos ni contenido histórico.

## Límites y hallazgos para el arquitecto

Doc 36 §§3/5.2 y V2-DA-176 aún describen la tarea mensual como prevista o sin
instalar; README de evidencia §9 y las capturas del 09/12 acreditan su instalación
y resultado 0. El informe recoge el estado posterior sin editar esas fuentes.
No se necesitan cambios de API, DDL, reglas ni tecnología.

NO PUDE COMPROBAR: contraste UptimeRobot, hora exacta del 11/11 y anuncio previo
de las ventanas; ensayo PITR en Azure y retirada de las 44 reglas, pendientes
del responsable. Tampoco se acredita RTO Azure con el tiempo local de 9,7 s.

Se respeta la excepción específica de esta continuación: no se cambia docs/tareas.md
ni se crea una rama o merge; el estado y la evidencia quedan en este control.
Sin acceso a coordinación ni credenciales; sin cambios en archivos protegidos,
Azure, bases, aplicación, ZIP, ACL, configuración, remotos, etiquetas o worktrees.
Los procesos propios de Word/Chromium y el servidor efímero se cierran al terminar.
La consulta CIM escalada confirma que no quedan procesos propios; se preserva
WINWORD.EXE PID 33228, abierto el 08/12/2026 a las 21:58 antes de esta revisión.
Commit de cierre: `docs(informe): incorporar las mejoras operativas del 09 de diciembre [V2-PROY]`;
su hash se entrega en la respuesta final. Merge: no realizado por instrucción.
