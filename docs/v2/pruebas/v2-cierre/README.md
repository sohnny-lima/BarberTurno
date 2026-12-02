# Evidencias · V2-CIERRE (cierre de la primera versión publicada)

Documento principal: [`../../35-cierre-primera-version.md`](../../35-cierre-primera-version.md). Rama `tarea/V2-CIERRE-correcciones`, desde `main` 79c2e01.

## 1. Revisiones independientes
| Revisión | Agente | Resultado |
|---|---|---|
| 195 · permisos, aislamiento e integridad (solo lectura) | Codex | 2 fallos medios (C-1, C-2); sin fugas entre barberías |
| c016 · código, pruebas, documentación y regresiones | Copilot | Sin defectos de código; 5 desfases documentales |
| g180a/b/c · 123 capturas frescas de recorridos completos | Gemini | 53 hallazgos; corregidos los validados (U-1…U-7) |
| c018 · diff de C-1/C-2 (Codex) | Copilot | Aprobado |
| g181 · diff de C-1/C-2 (Codex) | Gemini | 1 medio y 2 bajos (C-3), corregidos por el coordinador |
| c019 · diff de U-1…U-7 (Claude) | Copilot | 1 prueba faltante, añadida |
| c022 · diff de C-3 (Claude) | Copilot | Aprobado |
| g184 y g185 · capturas del build corregido y del definitivo | Gemini | U-1…U-7 corregidas; sin regresiones |
| c023 · diff del retoque de U-5 (Claude) | Copilot | Aprobado |

## 2. Pruebas
| Prueba | Resultado |
|---|---|
| `mvnw verify` completo (JaCoCo y doclint) | 4372/4372, BUILD SUCCESS (55:49 min) |
| Focales de C-3 | 74/74 |
| Frontend: lint, formato, unitarias y build | Correctos; 899/899 |
| E2E completo (Chromium y Firefox, 1440 y 360 px) | 136/136 (22,0 min), con el jar definitivo |

Jar definitivo: SHA-256 `e106effb68614bf4768368da2d987454dec33e17c7a458e6ba280c9a0c2b4ab0`.

## 3. Capturas
Están en [`capturas/`](capturas/), tomadas del build definitivo con datos ficticios del piloto local (Barbería Elegant y Barbería Kusi), nunca de producción. La herramienta es `frontend/tools/capturar-ux.mjs`, a 1440 × 900 y 390 × 844. `capturas/resumen.json` registra, por captura, el desborde horizontal y las infracciones de axe (WCAG 2.1 A/AA).

Capturas de las correcciones:
- U-1, la campana en su propia fila: `11-cliente-reserva-horas-escritorio`, `50-barbero-agenda-escritorio`.
- U-2, la hoja de la cita bajo la cabecera: `74-ux3-agenda-nota-celular`.
- U-3, la columna Precio: `22-dueno-citas-escritorio`.
- U-4, Primeros pasos e Inicio: `60-nueva-primeros-pasos-escritorio`, `61-nueva-inicio-escritorio`, `34-dueno-primeros-pasos-*`.
- U-5, el profesional en el resumen: `12-cliente-reserva-confirmar-celular`.
- U-6, los textos: `03-visitante-registro-*`, `04-visitante-reservar-elegant-celular`, `21-dueno-agenda-escritorio`, `25-dueno-admin-barberos-celular`, `40-dueno-cliente-ficha-escritorio`, `80-ux3-para-barberias-escritorio`.
- U-7, WhatsApp: `31-dueno-whatsapp-*`, `33-dueno-plan-escritorio`.
