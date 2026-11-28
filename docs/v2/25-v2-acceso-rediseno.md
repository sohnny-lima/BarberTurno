# BarberTurno v2 · 25 · Acceso, reservas y rediseño en blanco y negro (V2-ACC / V2-UI)

**Autorización del responsable (28/11/2026):**
- Sale del freeze para las correcciones de acceso y reservas.
- Rediseño en negro, blanco y grises por etapas.
- Google, después de resolver la conservación y el retorno.
- Ramas separadas, sin push, sin merge a `main` y sin despliegue en Azure todavía.

**Fuera de alcance:**
- Caja y comisiones: van en una entrega posterior.
- Alta de dueños en autoservicio: pendiente de decisión.
- Excepción C′ (vincular sin contraseña anulando la anterior).

**Origen:** propuestas [`23-propuesta-acceso-registro-google.md`](23-propuesta-acceso-registro-google.md) y [`24-propuesta-rediseno-panel.md`](24-propuesta-rediseno-panel.md). La 24 incluye la revisión cruzada de Codex 167 y Gemini g142 (§1.2).

## 1. Reparto y propiedad de archivos
**Regla:** un responsable por archivo, sin ediciones simultáneas. Codex hace una revisión breve, en solo lectura, de los cambios de identidad y seguridad. Claude coordina, integra, ejecuta las pruebas y hace los commits.

| Bloque | Rama · copia de trabajo | Implementa | Archivos |
|---|---|---|---|
| E1 frontend | `tarea/V2-ACC-E1-acceso-reservas` · `BarberTurno-acc` | Copilot (c006, c006b) | `core/negocio/negocio-actual.ts`, `core/auth/sesion-service.ts`, `core/api/clientes-api.ts`, `features/reservar/{reserva.store,reservar}.*`, `features/auth/{ingresar,registro}.*`, `ngsw-config.json`, `core/pwa/pwa.spec.ts`, `e2e/v2-acc-segunda-barberia.spec.ts`, `playwright.config.ts` |
| E1 servidor | misma rama | Claude (cambio pequeño) | `common/web/SpaForwardFilter.java`, `SpaForwardIT.java`; además, `features/negocios/negocio-vista.ts` (provisión de `ClientesApi`) |
| E1 pruebas del servidor | `tarea/V2-ACC-E1-pruebas` · `BarberTurno-acc-pruebas` | Codex 166 (base), Gemini g143b | `SegundaBarberiaIT.java` |
| E4 base visual | `tarea/V2-UI-E4-tokens` · `BarberTurno-ui` | Gemini g144; Claude: borde de controles e iconos PNG | `tailwind.css`, `styles.scss`, `theme-colors.scss`, `index.html`, `manifest.webmanifest`, `iconos/*`, `android/twa-manifest.json` |
| Inicio del panel | `tarea/V2-UI-panel-inicio` · `BarberTurno-ui-panel` | Gemini g145 | `features/inicio/*`, `negocio.routes.ts`, `layout/shell.*`, `core/diseno/*`, `app.ts` |

## 2. Decisiones
### V2-DA-121 · Alta expresa como cliente en otra barbería, sin cambios en el servidor
- **Cuándo aparece:** una cuenta con sesión y sin papel en la barbería B (`rol` nulo en `GET /api/n/{B}/sesion`) que confirma una reserva.
- **Qué ve:** una tarjeta con la barbería, la cuenta y los datos que verá la barbería (nombre, correo y teléfono). Botones «Registrarme y reservar» y «Ahora no».
- **Secuencia:**
  1. `POST /api/n/{B}/clientes/alta`, que ya existía.
  2. Recargar la sesión de la barbería.
  3. Reservar solo si el `rol` devuelto es `CLIENTE`.
- **409 `CONFLICTO`:** es el único error que se recupera. Si tras él la ficha está inactiva, se muestra un mensaje y no se reactiva nada.
- **Sin transacción conjunta:** la ficha puede quedar creada aunque la hora se ocupe. La franja la sigue revalidando el servidor, con el protocolo de bloqueos intacto.
- **Aceptación expresa por barbería (D4):** el clic hace de acción expresa en la interfaz, pero **no se persiste** una aceptación por barbería. Si el responsable decide D4, se validará en Java al dar el alta.
- **Pruebas:** `SegundaBarberiaIT` (4 casos) y `reserva.store.spec.ts`.

### V2-DA-122 · Borrador de reserva anónimo, excepción acotada a V2-DA-93
- **Qué es:** `sessionStorage` `barberturno.reserva`. Solo contiene barbería, papel, servicio, profesional preferido, fecha, inicio, profesional y la marca `guardadoEn`, sin datos personales.
- **Cuándo se guarda:** al completar la selección y al pulsar confirmar sin sesión.
- **Cuándo se borra:**
  - al reservar con éxito;
  - al cambiar la selección o de barbería;
  - al caducar, a las 2 h;
  - si al restaurarlo ya no es válido.
- **Restauración:** se revalida contra la disponibilidad real y nunca se confirma automáticamente.
- **El 401 del arranque de un visitante sin identidad** conserva solo esa clave. Cerrar sesión, un 401 con identidad y el cambio de cuenta lo siguen borrando todo, como antes.
- **El registro desde una barbería** deduce el papel del `returnUrl` y vuelve a él, en lugar de ir a «Mis barberías».

### V2-DA-123 · Prefijos del retorno OAuth reservados desde ya
- **Service worker:** `ngsw-config.json` excluye de `navigationUrls` `/oauth2`, `/oauth2/**`, `/login/oauth2` y `/login/oauth2/**`.
- **Servidor:** `SpaForwardFilter` los trata como prefijos técnicos, no como pantallas Angular. Sin cliente OAuth configurado responden 401 (`SpaForwardIT`).
- **Motivo:** la PWA y la TWA no deben interceptar el retorno de Google cuando se implemente (E11).

### V2-DA-124 · «Crear cuenta» sin barbería tiene salidas
`/registro` sin una barbería de retorno ofrece:
- ir a la última barbería usada;
- abrir una barbería por su enlace o nombre corto (validación de formato solo como ayuda);
- iniciar sesión;
- la indicación de usar el enlace de invitación.

No hay directorio público de barberías.

### V2-DA-125 · Base visual neutra con nombres de tokens heredados
- **Paleta:** la de 24 §6 en `tailwind.css`, con primitivas `--color-bt-*`. Los tokens semánticos existentes (incluidos los `verde*`) pasan a la paleta neutra sin renombrarse, para no tocar 20 hojas de estilo en esta etapa; se renombrarán al rediseñar cada pantalla.
- **Bordes:** el de los controles es `#8A8A8A` (3,4:1, WCAG 1.4.11).
- **Foco:** contorno de 2 px en negro.
- **Botones:** de Material en forma de píldora.
- **Tipografía:** Figtree con cursiva.
- **Comparación de títulos:** `html[data-titulos='cursiva'] .titulo-marca`, que se activa en local con `?titulos=cursiva` o `?titulos=rectos` (clave `bt-diseno.titulos`, que no se borra al cerrar sesión).
- **Color de la aplicación:** el manifest, `index.html` y la configuración TWA pasan a `#0A0A0A`. Los iconos se regeneran a partir de los SVG. **La APK no se regenera** en esta etapa.

## 3. Lo que no está probado
- Google no está implementado. Navegador, PWA y TWA siguen sin probar: requieren Google Cloud (23 §7) y un dispositivo.
- La APK no se ha regenerado con los colores nuevos.
