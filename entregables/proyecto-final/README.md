# BarberIA · Entrega final

Versión corregida y ampliada del 09/12/2026; sustituye a la del 08/12.
Se entregan únicamente el informe y el código; la evaluación oral queda a cargo del docente.

## Qué subir

- `BarberIA_Informe_Final.pdf`: informe listo para lectura.
- `BarberIA_Informe_Final.docx`: versión editable del mismo informe.
- `codigo/BarberIA-codigo-fuente.zip`: código fuente de `main`, `git archive` de `1c987a0` (09/12/2026); incluye el ensayo PITR revisado por Gemini. ZIP conservado sin regenerar.
- `SHA256SUMS.txt`, este `README.md` y `fuentes/`: integridad y regeneración.

## Estructura y evidencia

`fuentes/generadores/` conserva la tubería real del DOCX/PDF y sus datos de estructura.
Las 17 capturas completas se insertan en el capítulo final y están en
`docs/v2/pruebas/v2-proy/capturas/` del repositorio, con su `LEEME.md`.
La matriz de la rúbrica, con páginas comprobadas, está en el Anexo A del informe.
La aplicación publicada sigue identificada por c936eb7 y Flyway 123;
las pruebas y comprobaciones del 08 y 09/12 se distinguen del cierre histórico del 02/12.

## Cómo regenerar

Use una copia del repositorio y siga `fuentes/generadores/LEEME.md`.
Copie los generadores a `.local/informe-final-proy/`; requiere Node 24.21.0,
las dependencias de `package.json`, Python con pypdf/Pillow y Microsoft Word.
Ejecute `continuacion-199c.cjs`, exporte con `exportar-word-199b.ps1`, calcule
los rangos con `comprobar-199c.py --registrar-rangos` y repita generación/exportación.
Después renderice, revise figuras/índice, ejecute los controles de secretos y paquete,
y regenere `SHA256SUMS.txt` con `manifiesto.cjs` (detalle en el LEEME).
