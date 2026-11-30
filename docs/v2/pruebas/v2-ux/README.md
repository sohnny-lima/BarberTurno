# Evidencias · V2-UX, mejoras de interfaz de BarberIA (publicadas el 30/11/2026)

> Diseño y matriz referencia → BarberIA: [`../../33-mejoras-ux-referencia.md`](../../33-mejoras-ux-referencia.md). Cambio solo de frontend: sin migraciones ni cambios de API.

## 1. Versión publicada

| Dato                  | Valor                                                                                                       |
| --------------------- | ----------------------------------------------------------------------------------------------------------- |
| Commit desplegado     | merge `428cb18` en `main` (código idéntico a `6c51f78` de `tarea/V2-UX-mejoras`)                            |
| Artefacto             | jar de `6c51f78`, SHA-256 `E46D52F26254477B…`, 144 847 239 B: el mismo que pasó los E2E finales             |
| Base                  | `barberturno_v2_demo` sin cambios de esquema (Flyway 122)                                                   |
| Ventanas sin servicio | 14:52–14:56 (subida) y 15:00–15:04 (retirada de la prueba de humo), hora de Lima                            |
| PWA                   | nuevo `ngsw.json` (marca de tiempo 1796025260223 → 1796066107079): las instalaciones se actualizan al abrir |

## 2. Respaldo y reversión

`.local/respaldo-ux-20261130/` (fuera de Git): auditoría previa (Flyway 122, **0 barberías, 1 cuenta**: la del administrador), volcado completo, esquema y datos, ajustes de la App Service y el jar anterior (`app-antes.jar`, idéntico al de `29c6604`). Reversión: detener, subir `app-antes.jar` y arrancar (no hay migraciones que deshacer).

## 3. Pruebas y revisiones

| Comprobación                                | Resultado                                                                                                                                                                                                                                                                                                                                                                                                                 |
| ------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Unitarias del frontend                      | **860/860**; lint con comprobadores de estilo y de marca; `format:check`; _build_                                                                                                                                                                                                                                                                                                                                         |
| E2E (Chromium y Firefox, 1440 y 360 px)     | **124/124** sobre el jar desplegado (`6c51f78`); también en cada ronda intermedia                                                                                                                                                                                                                                                                                                                                         |
| CI de GitHub en `main` (`428cb18`)          | backend y frontend en verde                                                                                                                                                                                                                                                                                                                                                                                               |
| Capturas antes/después (`capturar-ux.mjs`)  | antes 65 y después 66 pantallas (después añade el diálogo «Nuevo servicio»); **0 desbordes y 0 infracciones axe WCAG 2.1 A/AA** en ambas; en 390 px «Guardar servicio» queda alcanzable                                                                                                                                                                                                                                   |
| Detector de Impeccable                      | sin hallazgos en los archivos de interfaz modificados                                                                                                                                                                                                                                                                                                                                                                     |
| Revisión cruzada                            | Codex 184 (3 hallazgos: especificidad del CSS móvil, reloj de la tarjeta, vacíos con inactivos ocultos) → corregidos y aprobados en 185; 186 y 187 (indicador de error de consulta) → corregidos, aprobados en 188. Gemini implementó el Inicio y los vacíos (g175), revisados por Claude y Codex                                                                                                                         |
| Producción (`verificar-barberia.ps1 -Humo`) | todas las críticas pasan: salud, HTTPS, páginas, PWA, `assetlinks`, textos de la versión servidos, registro de dueños cerrado (catálogo y API 409), Google y correo no ofrecidos, 401/403/404; humo con dos barberías temporales (alta, propietario por invitación, catálogo, reserva BT-121/122) y **aislamiento** (403/403/404/403). Retiradas con `limpiar-demo.psql` (ensayo y aplicación): **0 barberías, 1 cuenta** |

## 4. Capturas

- [`antes/`](antes/) y [`despues/`](despues/): el mismo recorrido local con el piloto ficticio Elegant/Kusi y una barbería recién creada; `resumen.json` con desborde y axe por pantalla. Las de «después» se tomaron con el jar de `95c60b8`. Los cambios posteriores (`59bc0bf` y `6c51f78`) solo afectan a la alerta que aparece cuando falla la consulta de horas, que estas pantallas no muestran. «Mis citas» (`13-…`) se volvió a capturar con el jar desplegado (`6c51f78`) reservando para el día siguiente, porque a esa hora ya no quedaban horas libres en el día y el recorrido automático no llegó a reservar.
- [`produccion/`](produccion/): producción real tras el despliegue: página pública de reservas con la descripción del servicio, horas y «Barbería no encontrada» con «Buscar otra barbería» (escritorio y celular), sobre la barbería temporal de la prueba de humo, ya retirada.

## 5. Pendientes (sin cambios)

Correo SMTP, Google OAuth, dominio propio, INDECOPI, datos reales del piloto con consentimiento, apertura del registro, cobro y comprobantes, APK en teléfono. Propuestas fuera de alcance: documento 33, §4.
