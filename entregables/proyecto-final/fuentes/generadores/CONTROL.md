# Control de la actualización de la versión publicada del 13/12/2026

Motivo: el 13/12 se publicó 70f8a1b (V2-UX4, Flyway 124) y el informe del 09/12 daba c936eb7
como versión vigente. Autorizado por el responsable. Rama `tarea/V2-UX4-informe`.

- Cambian solo las afirmaciones sobre la versión vigente (portada, presentación, Parte II, despliegue,
  conclusiones, fuentes y Anexo A) y se añade «Publicación del 13/12/2026» en Despliegue.
- Las 17 capturas, las métricas, las cifras del 02, 08 y 09/12 y el cuerpo histórico (páginas 5–81)
  no cambian: siguen siendo evidencia de c936eb7. No hay capturas nuevas de 70f8a1b.
- Se retira el pendiente de la clave de btadmin, restablecida por el responsable el 13/12 (doc 36).
- El ZIP de código se regenera con `git archive` de main en f8c7dc8 (antes 1c987a0), autorizado por el responsable:
  mismo código que 70f8a1b; solo difiere README.md. SHA-256 11533fce9f728f69cb7e73f2fe342bc33fb6072032ed174c1a9a03b2208028be.
- Resultado: 125 páginas (antes 124); `comprobar-199c.py` 52/52, índice sin errores, rangos del Anexo A
  recalculados en `rangos-199c.json`. Fuente de los datos: docs/v2/37-v2-ux4-reserva-visual.md §§7–8.
- Revisión visual y de coherencia de Gemini (g195): cuatro hallazgos menores corregidos, entre ellos los
  guiones bajos que el generador retiraba de nombres técnicos desde la Parte II.

Lo que sigue es el control de la versión anterior, del 09/12, con sus páginas de entonces.

# Control de la actualización de cortafuegos y PITR del 09/12/2026

Estado: Hecha, sin integrar. Continuación 199e desde el DOCX/PDF existente de 124 páginas.
Rama autorizada: `tarea/V2-PROY-informe-pitr`. Solo se versiona
`entregables/proyecto-final/`; sin push ni merge.

Fuentes: documento 36 §§5,7,8 (V2-DA-178), evidencia V2-PROY README §9,
commits 253e005 y 1c987a0. Se conserva la tubería 199b/199c y las 17 figuras.

## Cambios y resultado

- DOCX regenerado desde las fuentes existentes; índice actualizado y PDF
  exportado con Word. Se conservan 124 páginas y la versión de la página 4:
  «Versión corregida y ampliada del 09/12/2026; sustituye a la del 08/12».
- Cortafuegos: 44 de 44 reglas retiradas el 09/12 a las 09:06, con respaldo
  JSON previo; quedan 13 app-*, salud UP y segunda ejecución con 0 sobrantes.
  Se corrigen Pruebas, Mantenimiento, Limitaciones y Conclusiones.
- PITR: tres restauraciones Ready en PostgreSQL 18 con base presente,
  7,3 / 7,3 / 8,3 min; tercera SQL 123|29|0, igual que producción, total
  12,6 min y temporal borrado. RTO ≈11 min hasta consultar datos, dentro
  de las 4 h de RNF-09; no incluye promoción ni cambio de URL de la app.
  La evidencia es textual, sin nuevas figuras ni secciones.
- La clave disponible de btadmin no era vigente. Se documenta el cambio
  aleatorio exclusivamente en el temporal y la actualización pendiente
  de la clave registrada. Script V2-DA-178 revisado por Gemini, siete
  hallazgos corregidos. Se actualizan Mantenimiento, Limitaciones,
  Conclusiones y Anexo A.
- «Fuentes» unificado en la página 112 y en la referencia consecutiva de
  Monitoreo (página 105), conservando las fuentes de ambas líneas.
- README, plantilla e informe identifican el ZIP como git archive de
  1c987a0ded5c1f300ff7100bbc0251b0cc40a002. No se regenera ni modifica.
  SHA-256: 303d88a91571a2f00b019bdc400a4284e4b1dac27e5a581884f0963a772a4f3a.

## Comandos y comprobaciones

Entorno: Node 24.21.0 de fnm, Python administrado 3.12.13, pypdf 6.10.0,
Pillow 12.2.0 y Microsoft Word 16.0.20729.20032. Se usa la tubería y las
dependencias existentes; sin instalaciones, consultas a Azure ni bases.

1. `node documentos-final.cjs`; `node continuacion-199c.cjs`: código 0,
   17 capturas y 32 facsímiles APF2. Fuentes locales de la misma tubería.
2. `./exportar-word-199b.ps1 -Docx <absoluto> -Pdf <absoluto>`: código 0,
   índice actualizado, documento guardado y PDF exportado; Word cerrado.
3. `python comprobar-199c.py --registrar-rangos`: 124 páginas; los rangos
   calculados coinciden con los insertados, sin requerir otra exportación.
4. `node pdf-control-199c.cjs <PDF> <paginas-199e> 1.6`: código 0,
   124 páginas extraídas y 124 PNG. Revisión visual de las 16 hojas de
   control y de las nueve páginas modificadas a tamaño completo.
5. `python comprobar-199c.py`: **50/50**, cero errores de índice;
   cuerpo APF3 íntegro, 32 facsímiles intactos, 17 PNG idénticos en bytes
   a docs/v2/pruebas/v2-proy/capturas/, sin recorte ni deformación.
   Sin PITR o cortafuegos declarados pendientes, sin fuentes duplicadas.
6. Comparación con la entrega anterior: 115 páginas idénticas en píxeles;
   cambios solo en 93, 105, 110, 111, 112, 121, 122, 123 y 124.
   Las páginas históricas 5–88 no cambian. Los cuatro ZIP conservan
   bytes y SHA-256. El script dentro del ZIP coincide con git show de
   1c987a0 tras normalizar CRLF/LF conforme a .gitattributes.
7. `python sincronizar-fuentes-199c.py`; `node revisar-secretos.cjs`:
   **0 hallazgos en 38 entradas** (PDF completo, OOXML/metadatos DOCX,
   README y fuentes). Revisión visual complementaria, sin OCR ni
   acceso a valores de credenciales privadas.
8. `node manifiesto.cjs`: SHA256SUMS regenerado para **46 archivos**.
   `node validar-paquete.cjs`: **12/12**, código 0. Tras copiar el control
   final, se repiten secretos, manifiesto e integridad con los bytes finales.
9. Control final: sintaxis de fuentes, UTF-8 sin BOM, LF general/CRLF
   PowerShell, alcance exclusivo de la entrega y `git diff --check`.

Rangos verificados contra índice y Anexo A:

| Subtítulo | Páginas |
|---|---|
| Pruebas de software y seguridad | 90–96 |
| Despliegue del proyecto | 97–102 |
| Monitoreo del proyecto | 103–109 |
| Mantenimiento del proyecto | 110–115 |
| Construcción del proyecto final | 116–120 |

Anexo A: 123; fuentes y referencia del ZIP: 124.

## Incidencias y resolución

Salidas de fallo resumidas, sin secretos:

```text
AssertionError: comparación binaria del script ZIP con git show.
fnm: Can't create the symlink for multishells; Acceso denegado (os error 5).
Word COM: 80070005 Acceso denegado (E_ACCESSDENIED).
browserType.launch: Executable doesn't exist at D:\Caches\ms-playwright\...
FileNotFoundError: LibreOffice soffice.exe was not found on PATH
Git: fatal: Unable to create '.git/index.lock': Permission denied
```

La comparación del ZIP se corrigió normalizando únicamente los finales de
línea: 110 CRLF en el archivo ZIP y LF en el objeto Git; contenido idéntico.
No se modificó el ZIP. fnm y Word se repitieron mediante escalada aprobada,
sin cambiar ACL, propietarios ni configuración. Se fijó la caché existente
PLAYWRIGHT_BROWSERS_PATH por proceso a frontend/tmp/navegadores.
render_docx.py se intentó y diagnosticó: falta LibreOffice. La exportación
requerida se hizo con Word y su PDF se renderizó íntegro mediante PDF.js;
no se instaló software ni se sustituyó el motor de exportación solicitado.
El índice Git también necesita escalada por sus permisos; no se cambian ACL,
propietarios ni configuración para preparar o crear el commit autorizado.

## Decisiones menores, deuda y límites

Se mantienen nombres de la tubería y rangos porque siguen coincidiendo con
el PDF final; no se inicia desde cero ni se cambia el diseño. Se refuerzan
los controles existentes para estados obsoletos, btadmin, fuentes duplicadas
y commit/hash del ZIP. Sin Java ni Javadoc nuevo; no se ejecutan suites del
producto para una corrección exclusivamente documental.

Hallazgo operativo conservado: falta actualizar la clave registrada de
btadmin. No se accede a ella ni se cambia en esta continuación. Hallazgo
heredado para el arquitecto: doc 36 §5.2 aún describe la tarea mensual como
sin registrar, mientras su §8 y el README §9 acreditan su instalación.
El informe conserva el estado posterior; las fuentes protegidas no se editan.

NO PUDE COMPROBAR: estado actual directo de Azure, la vigencia de la clave
registrada de btadmin y el contraste externo con UptimeRobot; se utiliza
la evidencia versionada del responsable. El render auxiliar de LibreOffice
no pudo ejecutarse; la exportación Word y los 124 PNG sí se comprobaron.

La instrucción específica limita los commits a entregables/proyecto-final/:
estado y evidencia quedan aquí, sin editar docs/tareas.md ni docs/pruebas/.
Sin push, merge, remotos, etiquetas, publicación, servicios nuevos o pagos.
Sin lectura de coordinación, secretos expuestos, datos reales de prueba,
cambios en Azure, bases, aplicación, históricos, archivos protegidos, ZIP,
ACL o configuración. No se crean worktrees ni servidores persistentes.
Word, Chromium de control y servidor efímero están cerrados; los procesos
preexistentes del usuario se preservan. Commit de cierre por el asunto
`docs(informe): actualizar cortafuegos y ensayo PITR de Azure [V2-PROY]`;
su hash se entrega en la respuesta final. Merge: ninguno, por instrucción.

## Corrección editorial posterior del bloque de código adjunto

Estado: Hecha, continuación sobre 032f81a en la misma rama autorizada.
Se elimina la nota interna del bloque «Código adjunto», del README y de
README.plantilla.md. Se conserva exactamente la identificación del archivo,
git archive de main en 1c987a0 (09/12/2026) y la revisión de Gemini.
El ZIP fue regenerado por el responsable en 3ef0a35 a partir de 1c987a0;
sus bytes no se modifican en esta corrección.

El bloque está en la página 124, bajo «Fuentes y trazabilidad documental»;
el Anexo A ocupa la 123. Se regenera con la misma tubería y Word, sin alterar
el diseño ni el contenido restante. Los cinco rangos siguen siendo
90–96, 97–102, 103–109, 110–115 y 116–120; total 124 páginas.

Verificaciones repetidas: documentos-final.cjs y continuacion-199c.cjs,
exportación Word con actualización del índice y guardado del DOCX,
comprobar-199c.py --registrar-rangos, pdf-control-199c.cjs (124 PNG),
comprobar-199c.py **50/50** y comparación con 032f81a: solo la página 124
cambia en texto y píxeles; bloque final exacto. Revisión visual de esa página,
del índice y del Anexo A; 17 figuras con bytes originales y sin deformación.
revisar-secretos.cjs **0 hallazgos en 38 entradas**; manifiesto regenerado
para 46 archivos y validar-paquete.cjs **12/12**. Se repiten los controles
de secretos e integridad tras este cierre. Sin incidencias nuevas; Word y
Git usan la escalada ya necesaria en este entorno, sin modificar permisos.

Sin cambios fuera de la entrega, en los cuatro ZIP, en Azure ni en el producto;
sin push, merge o procesos propios restantes. Commit de corrección por asunto
`docs(informe): retirar la nota interna del ZIP adjunto [V2-PROY]`;
hash en la respuesta final. Mismos límites y entorno del cierre anterior.
