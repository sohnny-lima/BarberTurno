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
- **Foco:** contorno de 3 px en negro (estándar vigente que comprueban los E2E).
- **Botones:** de Material en forma de píldora.
- **Tipografía:** Figtree con cursiva.
- **Comparación de títulos:** `html[data-titulos='cursiva'] .titulo-marca`, que se activa en local con `?titulos=cursiva` o `?titulos=rectos` (clave `bt-diseno.titulos`, que no se borra al cerrar sesión).
- **Color de la aplicación:** el manifest, `index.html` y la configuración TWA pasan a `#0A0A0A`. Los iconos se regeneran a partir de los SVG. **La APK no se regenera** en esta etapa.

## 3. Lo que no está probado
- Google no está implementado. Navegador, PWA y TWA siguen sin probar: requieren Google Cloud (23 §7) y un dispositivo.
- La APK no se ha regenerado con los colores nuevos.

## 4. Google, fase 1: contrato (casos A, B, C y D; sin C′)
Diseño de origen: propuesta 23 §3.2–§3.4, §6 y §9, con las correcciones de Codex (24 §4.2 y §1.2). **Está desactivado por defecto:** sin `BT_GOOGLE_HABILITADO=true` y sin el cliente de Google Cloud, todo sigue como hoy.

### V2-DA-126 · OAuth2 Client en el servidor, con estado en cookies firmadas
- **Dependencia:** `org.springframework.boot:spring-boot-starter-security-oauth2-client`, con la versión del BOM de Boot 4.1.1 (Spring Security 7.1.1). Fuente: [coordenadas de Boot 4.1](https://docs.spring.io/spring-boot/4.1/appendix/dependency-versions/coordinates.html), consultada el 28/11/2026.
- **Activación:** `oauth2Login` solo se activa con `barberturno.google.habilitado=true` (`BT_GOOGLE_HABILITADO`) y con `BT_GOOGLE_CLIENT_ID` y `BT_GOOGLE_CLIENT_SECRET`. Desactivado, `/oauth2/**` y `/login/oauth2/**` siguen cerrados (401, V2-DA-123).
- **Alcances y validación:** `openid email profile`, *Authorization Code* con PKCE, `state` y `nonce`. Spring valida la firma, `iss`, `aud`, `exp` y `nonce` del ID token.
- **Petición de autorización:** como la API es `STATELESS`, se guarda en la cookie `BT_OAUTH`. Su contenido es JSON firmado con HMAC-SHA256 con la clave JWT existente (nunca serialización Java) y la cookie es `HttpOnly`, `SameSite=Lax`, `Secure` según el perfil, `Path=/` y 5 min de vida. **Es de un solo uso:** se borra al leerla.
- **Inicio:** `GET /oauth2/authorization/google?returnUrl=<ruta relativa>`. Un `returnUrl` que no empiece por `/` o que empiece por `//` se descarta. El `returnUrl` y el propósito (`ENTRAR` o `VINCULAR`) viajan dentro de `BT_OAUTH`, nunca se reflejan sin validar.
- **Resultado:** el *callback* nunca devuelve JSON. Redirige a la SPA `/acceso/google?resultado=<ok|completar|vincular|confirmar-vinculo|cancelado|error>[&returnUrl=…]` y emite `BT_SESION` (`Strict`) y `XSRF-TOKEN` solo en el resultado `ok`.
- **Logs:** solo el id de usuario y el resultado, nunca `sub`, correo, códigos ni tokens.
- **Un solo uso de `BT_OAUTH` (decisión del arquitecto, 28/11/2026, revisión Codex 169 #3):** la cookie se borra al leerla, pero el servidor no guarda estado. Una copia de su valor podría reconstruir la misma petición de autorización mientras no caduque (5 min). Se acepta sin estado consumible en el servidor por tres motivos:
  1. Sin el `code` de Google, que es de un solo uso y está ligado a `redirect_uri` y al `code_verifier` (PKCE), la copia no sirve para nada.
  2. El `nonce` del ID token debe coincidir con el de la cookie.
  3. El robo de una cookie `HttpOnly` ya implica controlar el navegador.

  Si un día se exigiera un uso único en el servidor, bastaría con una tabla de `state` consumidos con caducidad.
- **`BT_GOOGLE_INICIO`** (propósito `VINCULAR`): se consume al iniciar la autorización. La confirmación final exige siempre la sesión de la misma cuenta con la misma `tokenVersion`.
- **Desactivado** (`BT_GOOGLE_HABILITADO=false`): `GET /api/auth/proveedores` responde 200 con `google:false`. Los demás endpoints `/api/auth/google/**` y `POST /api/n/{slug}/registro/google` responden 404, también los que consumen pendientes emitidos antes de desactivarlo. Las rutas `/oauth2/**` y `/login/oauth2/**` siguen cerradas con 401 (V2-DA-123). Precisado por la revisión Codex 170.

### V2-DA-127 · Tabla `identidad_externa` y contraseña opcional (V119)
- **Tabla:** `identidad_externa (id, usuario_id FK, proveedor CHECK ('GOOGLE'), sujeto varchar(255), correo_proveedor varchar(254), creado_en, ultimo_uso_en)`, con `UNIQUE (proveedor, sujeto)` y `UNIQUE (usuario_id, proveedor)`. Es una tabla de plataforma sin RLS, como `membresia`, y el rol de la aplicación solo tiene DML.
- **Contraseña opcional:** `usuario.password_hash` admite `NULL`, en el DDL y en `Usuario.java`. El login con un hash nulo da el mismo rechazo genérico y tarda lo mismo (`hashFicticio`).
- **Auditoría:** se amplía el CHECK de `auditoria_plataforma.accion` (V113) con `VINCULAR_GOOGLE`.

### V2-DA-128 · Casos y endpoints
Google solo dice quién es la persona: **nunca** concede membresías, fichas ni el rol de plataforma. `ADMIN_PLATAFORMA` no puede entrar ni vincular con Google (D7). La cookie `BT_GOOGLE_PENDIENTE` es JSON firmado, `HttpOnly`, `SameSite=Lax`, de 10 min y un solo uso. Lleva el tipo, `sub`, el correo y el nombre de Google y, solo en D, `usuarioId` y `tokenVersion`.

| Caso al volver | Respuesta |
|---|---|
| A · `sub` vinculado a una cuenta activa | Sesión iniciada; se actualiza `ultimo_uso_en`; `resultado=ok`. Una cuenta inactiva o `ADMIN_PLATAFORMA` da `error` genérico |
| B · `sub` nuevo y ninguna cuenta con ese correo | Exige `email_verified=true` (si no, `error`). Pendiente `REGISTRO`; `resultado=completar` |
| C · `sub` nuevo con una cuenta con el mismo correo | Pendiente `VINCULAR_CONTRASENA`; `resultado=vincular`. **Nunca** se vincula solo porque coincida el correo |
| D · propósito `VINCULAR`, iniciado con sesión | Pendiente `VINCULAR_SESION` con `usuarioId` y `tokenVersion`; `resultado=confirmar-vinculo` |

| Endpoint | Regla |
|---|---|
| `GET /api/auth/proveedores` | `{ "google": boolean }`. Es público |
| `POST /api/auth/google/vinculacion` | Con sesión y CSRF. Prepara el propósito `VINCULAR` para el usuario y su `tokenVersion` (cookie firmada `BT_GOOGLE_INICIO`, 5 min) y devuelve `{ "url": "/oauth2/authorization/google?returnUrl=/perfil" }`. Un `ADMIN_PLATAFORMA` recibe 403 |
| `GET /api/auth/google/pendiente` | Tipo, correo y nombre del pendiente, o 404 |
| `POST /api/auth/google/vincular` `{password}` | C, sin sesión y con CSRF. Comprueba la contraseña de la cuenta del correo pendiente **por el mismo camino que el login** (RN-25: intentos y bloqueo); vincula, audita e inicia sesión. Si ya está vinculada, 409 `IDENTIDAD_YA_VINCULADA`; si es `ADMIN_PLATAFORMA`, 403 |
| `POST /api/auth/google/vincular/confirmar` | D, con sesión y CSRF. Exige `pendiente.usuarioId` = el principal y una `tokenVersion` igual a la vigente; si no, 409 `CONFLICTO` sin vincular. Si el `sub` está en otra cuenta, 409 `IDENTIDAD_YA_VINCULADA` sin revelar cuál; si la cuenta ya tiene Google, 409 `CONFLICTO` |
| `POST /api/n/{slug}/registro/google` `{telefono, aceptaPrivacidad}` | B, con CSRF. Crea en una transacción la cuenta sin contraseña, la identidad y la ficha en esa barbería, como `RegistroNegocioController`, e inicia sesión. Dos *callbacks* con el mismo `sub` dejan una sola cuenta (`UNIQUE`) |

**Errores nuevos de `ErrorCodigo`:** `IDENTIDAD_YA_VINCULADA` y `CORREO_NO_VERIFICADO`. El pendiente ausente, caducado o manipulado da 404 `NO_ENCONTRADO`. **Un solo uso:** el servidor no guarda estado, así que el pendiente se borra en el navegador cuando la operación termina bien (una contraseña incorrecta en C **no** lo consume, para poder corregirla dentro de los 10 min y con el límite RN-25). Si alguien reenvía el valor copiado de una cookie ya usada (dentro de sus 10 min), la operación no crea ni vincula nada: responde 409 (`IDENTIDAD_YA_VINCULADA` o `CONFLICTO`) porque la identidad ya existe. Precisado el 28/11/2026 por las pruebas g147.

**Fuera de la fase 1:** invitaciones con Google, desvincular (`DELETE`), C′, One Tap y verificación de marca.

### V2-DA-129 · Frontend de Google
- **Botón «Continuar con Google»:** es un enlace a `/oauth2/authorization/google?returnUrl=…`, con el logotipo oficial sin alterar. Solo se muestra si `GET /api/auth/proveedores` da `google: true`.
- **Ruta `/acceso/google`:** interpreta `resultado` y muestra el formulario que toque: completar (teléfono y aceptación, solo con una barbería de retorno), vincular (contraseña) o confirmar la vinculación. Ante `cancelado` o `error`, vuelve con la selección intacta (borrador de visitante, V2-DA-122).
- **Perfil:** sección «Cuentas vinculadas» con «Vincular Google».
- **Navegadores internos** de Instagram, Facebook o WhatsApp: aviso «Abra este enlace en Chrome o use su correo».
- **Sin reglas de identidad en el cliente:** el servidor decide el caso.

### Pruebas exigidas
- **Servidor:** proveedor OIDC falso con un *callback* real (firma, `nonce`, `state` y PKCE); cada caso y cada error de la tabla; `BT_OAUTH` y el pendiente manipulados, caducados o reutilizados; `returnUrl` absoluto; CSRF; permisos sin cambios; logs sin `sub` ni correo.
- **Frontend:** cada resultado con su acción; el botón oculto si el proveedor está deshabilitado.
- **En dispositivo**, cuando haya cliente de Google Cloud: navegador, PWA y APK TWA. **Nada de eso está probado todavía.**
