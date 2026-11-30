# Evidencias · V2-UX2, última revisión visual de BarberIA (30/11/2026)

> Pulido de presentación sobre `428cb18` (V2-UX). Solo frontend: sin cambios de backend, API, permisos ni migraciones. Detalle de la revisión: [`../../../pruebas/v2-ux2-189.md`](../../../pruebas/v2-ux2-189.md).

## 1. Método

- **Guías:** Impeccable 4.12.1 (actualizado hoy; `craft-floor`, `audit`, `polish`, `mode-operate`) y UI/UX Pro Max 2.13.0 (`quick-reference`, `pro-rules`). El detector de Impeccable 4.12.1 no encontró problemas en `frontend/src/app`.
- **Implementación:** Codex (encargo 189) revisó las 66 capturas de V2-UX y la web comercial. Propuso 8 correcciones y el coordinador aceptó 6.
- **Revisión:** el coordinador revisó el diff y ejecutó las pruebas. Codex revisó en solo lectura las correcciones del coordinador (190).

## 2. Cambios integrados

| Pantalla | Cambio |
| --- | --- |
| Reportes y Bandeja de WhatsApp (celular) | La barra superior muestra un título breve («Reportes», «WhatsApp») en lugar de uno recortado. El `h1` conserva el título completo. |
| Reservar (celular) | La foto pasa a ser una franja de 64 px y deja ver los servicios antes. |
| Configuración | La separación entre secciones baja de 64 a 24 px. |
| Equipo | El chip de estado deja de tener altura de botón y se elimina el margen sobrante sobre «Mostrar revocadas». |
| Vínculo de WhatsApp del barbero | Trato de «usted», como en el resto de la app. |
| `/para-barberias` | «Empezar prueba gratis» solo aparece si el servidor confirma que el registro está abierto. Antes aparecía mientras cargaba el catálogo o si fallaba. |
| `/terminos` | Se retira «Registrar barbería». El alta solo se ofrece desde `/para-barberias`. |

**No integradas:**

- **Retirar las filas «Próximamente» del plan Pro.** Contradice V2-DA-142.
- **Quitar el anillo de foco propio de los campos.** El E2E 01 lo exige (revisión g156b).

## 3. Pruebas

| Comprobación | Resultado |
| --- | --- |
| Unitarias, lint (estilo y marca), formato y _build_ | **862/862**, todo en verde |
| E2E (Chromium y Firefox, 1440 y 360 px) | **124/124** con el jar desplegado. La primera ronda detectó la regresión del foco, que se revirtió. |
| Capturas (`capturar-ux.mjs`) | 66 pantallas, **0 desbordes y 0 infracciones axe**. El botón de guardar del diálogo «Nuevo servicio» queda visible en celular. |

En [`despues/`](despues/) están las capturas, que se comparan con [`../v2-ux/despues/`](../v2-ux/despues/). La de Reportes en celular se tomó mientras cargaban las cifras.

## 4. Publicación (30/11/2026)

| Dato | Valor |
| --- | --- |
| Commit desplegado | merge `2dd2f92` en `main` (mismo código que `8cd4478`); CI de GitHub en verde (backend y frontend) |
| Artefacto | jar de `8cd4478`, SHA-256 `195580cd3b0682fd…`, 144 847 323 B: el mismo que pasó los E2E 124/124 |
| Respaldo previo | `.local/respaldo-ux2-20261130/` (fuera de Git): Flyway 122, **0 barberías y 1 cuenta**, volcados completo, de esquema y de datos, ajustes y `app-antes.jar` (= `428cb18`, SHA-256 `E46D52F2…`) |
| Incidencia | La primera subida completa por la API VFS de Kudu se cortó (HTTP 100 y después 502) y dejó un `app.jar` parcial. La aplicación arrancó con él y dio 503. Recuperación: aplicación detenida, jar subido en 6 partes de 25 MB, unidas en el servidor y comprobadas con SHA-256, y copia a `wwwroot` (`mv` sobre el montaje borró el destino). Ninguna versión intermedia llegó a arrancar, así que la base no cambió. |
| Sin servicio | de 17:46:47 a 18:00:15 (hora de Lima) |
| Verificación (`verificar-barberia.ps1`) | Pasan todas las críticas: salud, HTTPS, páginas, PWA con manifiesto nuevo (1796066107079 → 1796076275214), `assetlinks`, textos UX y UX2 servidos, registro cerrado (catálogo y API 409), Google y correo no ofrecidos, 401/403/404, ingreso del administrador y 0 barberías. Sin prueba de humo: el backend no cambió y el aislamiento lo cubren los E2E y la prueba de humo de `428cb18`. |
| Capturas de producción | [`produccion/`](produccion/): `/para-barberias` con el aviso de alta cerrada y sin enlaces al alta (0 en celular y escritorio) y `/terminos` sin «Registrar barbería» |

Observaciones pendientes, sin desplegar:

- El texto de marca de la web comercial tutea («Organiza tu agenda…») y el resto de la página usa «usted».
- El aviso informativo usa un tono azul, que choca con la regla «sin acentos azules» (es un color semántico de `aviso-info`).
