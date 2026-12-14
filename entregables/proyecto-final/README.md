# BarberIA · Entrega final

Versión actualizada del 13/12/2026; sustituye a la del 09/12.
Se entregan únicamente el informe y el código; la evaluación oral queda a cargo del docente.

## Qué subir

- `BarberIA_Informe_Final.pdf`: informe listo para lectura.
- `BarberIA_Informe_Final.docx`: versión editable del mismo informe.
- `codigo/BarberIA-codigo-fuente.zip`: código fuente de `main`, `git archive` de `f8c7dc8` (13/12/2026); mismo código de la versión publicada `70f8a1b`, solo difiere en `README.md`.
- `SHA256SUMS.txt`, este `README.md` y `fuentes/`: integridad y regeneración.

## Estructura y evidencia

`fuentes/generadores/` conserva la tubería real del DOCX/PDF y sus datos de estructura.
Las 17 capturas completas se insertan en el capítulo final y están en
`docs/v2/pruebas/v2-proy/capturas/` del repositorio, con su `LEEME.md`.
La matriz de la rúbrica, con páginas comprobadas, está en el Anexo A del informe.
La aplicación publicada es 70f8a1b, con Flyway 124, desde el 13/12; las capturas son de c936eb7;
las pruebas y comprobaciones del 08 y 09/12 se distinguen del cierre histórico del 02/12.

## Cómo regenerar

Use una copia del repositorio y siga `fuentes/generadores/LEEME.md`.
Copie los generadores a `.local/informe-final-proy/`; requiere Node 24.21.0,
las dependencias de `package.json`, Python con pypdf/Pillow y Microsoft Word.
Ejecute `continuacion-199c.cjs`, exporte con `exportar-word-199b.ps1`, calcule
los rangos con `comprobar-199c.py --registrar-rangos` y repita generación/exportación.
Después renderice, revise figuras/índice, ejecute los controles de secretos y paquete,
y regenere `SHA256SUMS.txt` con `manifiesto.cjs` (detalle en el LEEME).
