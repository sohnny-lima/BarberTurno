# Evidencias · BarberIA v2 estable (publicada el 30/11/2026)

> Encargo del responsable (30/11/2026): marca definitiva **BarberIA**, completar el alcance, revisión técnica, integración en `main`, push y despliegue en el Azure existente. Registro público de dueños **cerrado**; Caja y Comisiones fuera; sin contrataciones ni dominios.

## 1. Versión publicada
| Dato | Valor |
|---|---|
| Commit desplegado | `29c6604` (merge en `main`; árbol idéntico a `172cfed` de `tarea/V2-SAAS-plataforma`) |
| Artefacto | `barberia-29c6604.jar`, SHA-256 `872041C3E457DC32…`, 144 842 936 B (el mismo que pasó el E2E final) |
| Aplicación | App Service `barberturno-web-202610` (perfil `prod`) |
| Web comercial | https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net/para-barberias |
| Aplicación | https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net/ (acceso en `/ingresar`, reservas en `/n/{slug}/reservar`) |
| Base | `barberturno_v2_demo`: Flyway **118 → 122** (V119 identidad externa, V120 recuperación, V121 suscripciones, V122 exportación), 0 fallidas |
| Ventanas sin servicio | 03:12–03:17 (subida y migraciones) y 03:20–03:25 (retirada de la prueba de humo), hora de Lima |

## 2. Respaldo y reversión
Respaldo previo en `.local/respaldo-barberia-20261130/` (fuera de Git): volcado completo de la base y del esquema, datos de plataforma, ajustes de la App Service y el jar desplegado antes (`app-antes.jar`, idéntico a `740ee71`). Auditoría previa: Flyway 118, **0 barberías, 1 cuenta (el administrador de la plataforma), 0 cuentas reales**. Reversión: detener la aplicación, restaurar `base-completa-antes-barberia.dump`, subir `app-antes.jar` y arrancar. Además, las copias automáticas de Azure (7 días).

## 3. Pruebas y revisiones
| Comprobación | Resultado |
|---|---|
| CI de GitHub en `main` (`29c6604`) | **backend y frontend en verde** |
| Backend `verify` integrado (JaCoCo y Javadoc `doclint`) | 4316/0 antes de la marca; después, pruebas afectadas en verde (recuperación, Google, Excel, vínculo profesional) y CI completa en verde |
| Frontend | 834/834 unitarias, lint con comprobador de estilos y de marca, `format:check`, build |
| E2E (Chromium y Firefox, 1440 y 360 px) | **124/124** sobre el árbol publicado |
| Producción · verificación estática (`verificar-barberia.ps1`) | salud, HTTP→HTTPS, páginas con `<title>BarberIA</title>`, PWA (manifest con `id`/`start_url`/`scope` intactos, service worker, `ngsw.json` sin `/api`), `assetlinks` con la misma firma, textos de la marca servidos y sin «Turnofino» ni IA anunciada, **registro de dueños cerrado** (catálogo y API 409), Google y recuperación por correo **no ofrecidos** (sin configurar), 401/403 sin sesión o sin CSRF, barbería inexistente 404, administrador entra: **todas las críticas pasan** |
| Producción · prueba de humo (`-Humo`) | dos barberías temporales creadas por la API real: alta desde la plataforma, propietario por invitación, servicio, barbero y horario, suscripción `PILOTO`, cliente registrado y **reserva confirmada** en cada una; **aislamiento**: cliente A no ve la reserva de B (403), propietario A no lista ni escribe en B (403), id de B por la ruta de A (404). Retiradas después con `tools/v2/limpiar-demo.psql` (ensayo + aplicación, aplicación detenida): **0 barberías y 1 cuenta** de nuevo |
| Revisiones de esta entrega | Codex 182 (publicación: formato de la CI y espacio final → corregidos; migraciones aptas con la app detenida), Codex 183 (recuperación por correo: 2 hallazgos → corregidos). Las fases anteriores: Codex 175–181 y Gemini g168/g169 ([`../v2-saas/README.md`](../v2-saas/README.md)) |

## 4. Marca BarberIA
`MARCA` y `Marca.NOMBRE` centralizados; isotipo «B» (Zinc 950 + Zinc 50) en cabeceras, acceso e iconos PWA/TWA; título y metadatos; correo de recuperación con la marca; capturas de la web de ventas regeneradas; sin «IA» como función. Identificadores técnicos sin cambios (paquete Java, bases, roles, paquete Android `pe.barberturno.app`, `id`/`start_url` de la PWA).

## 5. APK
`D:\Android\BarberIA-1.1.0.apk` (y `BarberIA-1.1.0.aab`): paquete `pe.barberturno.app`, versión **1.1.0 (código 2)**, etiqueta «BarberIA», firmada con la clave de distribución (huella `3F:D9:…:23:83`, la misma de la 1.0.0 y de `assetlinks.json`), así que se instala como actualización. **No probada en un teléfono** (pendiente del responsable).

## 6. Capturas reales
- Producción (sin datos cargados): [`capturas/`](capturas/) — web comercial, inicio, acceso, alta cerrada, recuperación no disponible, términos (escritorio y celular) y panel de la plataforma. 13 capturas, 0 desbordes.
- Recorrido completo con el piloto ficticio Elegant/Kusi (local, mismo jar): [`../v2-saas/capturas/`](../v2-saas/capturas/) — 32 capturas regeneradas con BarberIA, 0 desbordes.

## 7. Pendientes externos (no verificados ni anunciados como disponibles)
- **Correo:** proveedor SMTP con remitente verificado y `BT_MAIL_*`, `BT_URL_PUBLICA`; hasta entonces la recuperación por correo no se ofrece.
- **Google:** proyecto de Google Cloud con cliente OAuth (pantalla de consentimiento «BarberIA», URI de retorno del dominio) y `BT_GOOGLE_*`; hasta entonces el botón no aparece.
- **Dominio** propio (la web sigue en el dominio de Azure) y **registro de la marca** en INDECOPI.
- **Piloto real** de Elegant y Kusi: datos reales (dirección, horarios, servicios, precios, equipo y correos de los propietarios) con su consentimiento; con ellos, el administrador crea cada barbería desde la plataforma y envía la invitación.
- **Apertura del registro público** (`barberturno.saas.registro-abierto`), cuenta de cobro y comprobantes; términos y privacidad revisados.
- **APK en teléfono** y, si se desea, ficha de Google Play.
