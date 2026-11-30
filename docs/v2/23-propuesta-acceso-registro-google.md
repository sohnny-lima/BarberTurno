# BarberTurno v2 · 23 · Propuesta: acceso, registro y reserva (con «Continuar con Google»)

> **Actualización 28/11/2026:** ampliada y corregida por [24-propuesta-rediseno-panel.md](24-propuesta-rediseno-panel.md) §4. P3 ya se reprodujo en ejecución (`SegundaBarberiaIT`, 2/2); C′ (D5) queda fuera de esta fase; el parent actual trae Spring Security 7.1.1 (no 7.2); y hay hallazgos nuevos sobre `sessionStorage` ante un 401 y sobre `ngsw-config.json` que deben resolverse antes de Google.
>
> **Estado: propuesta · 28/11/2026. No implementada ni autorizada.** Requiere las decisiones de §10 y la autorización del responsable para salir del freeze (AGENTS.md §5). Fuentes consultadas el 28/11/2026. Cuando se apruebe, las decisiones se registrarán como MJ/V2-DA y se crearán las tareas en `10-backlog.md`.

## 0. Resumen
1. **El recorrido actual ya es, en lo esencial, el que se propone:** se puede ver la barbería, elegir servicio, profesional (o cualquiera) y hora sin cuenta, y la identificación se pide al pulsar «Confirmar reserva» conservando la selección. Lo que falla son **las salidas**: pantallas sin acción útil y un caso que hoy impide reservar.
2. **Hay un defecto que va antes que Google** (confirmado leyendo el código, sin reproducirlo en ejecución): una persona que ya tiene cuenta (registrada en otra barbería o invitada como personal) **no puede hacerse cliente de una segunda barbería desde la web**. El registro le responde «El correo ya está registrado» y, si ingresa, la reserva se rechaza. Afecta a la misma persona en varias barberías y a quien trabaja en un negocio y es cliente en otro.
3. **Recomendación sobre Google:** añadir «Continuar con Google» **junto a** correo y contraseña (no en lugar de ella), con el flujo de servidor *Authorization Code* de **Spring Security OAuth2 Client** (redirección completa, sin script de Google en la SPA), la clave estable `sub` en una tabla nueva y **sin vincular cuentas solo porque el correo coincide**.
4. **Orden:** fase 0 (salidas y defecto de la segunda barbería, sin Google) → fase 1 (Google) → fase 2 (mejoras posteriores).
5. Lo externo (Google Cloud, secretos en Azure, dominio) y la salida del freeze los decide el responsable (§10).

---

## 1. Diagnóstico del flujo actual

### 1.1 Stack (confirmado)
Angular 22 (componentes *standalone*, signals, Angular Material) · Spring Boot 4.1.1 / Java 21 (`backend/pom.xml`) · PostgreSQL 18 con RLS. Sesión propia: JWT en la cookie `BT_SESION` `HttpOnly; SameSite=Strict` ([CookieSesion.java:44](../../backend/src/main/java/pe/barberturno/common/security/CookieSesion.java#L44)), CSRF de SPA con `XSRF-TOKEN` ([SecurityConfig.java:65](../../backend/src/main/java/pe/barberturno/common/security/SecurityConfig.java#L65)), sesión `STATELESS` y CSP estricta `script-src 'self'; connect-src 'self'` ([SecurityConfig.java:125-128](../../backend/src/main/java/pe/barberturno/common/security/SecurityConfig.java#L125-L128)). `server.forward-headers-strategy: framework` ya está activo ([application.yml:28](../../backend/src/main/resources/application.yml#L28)). Azure App Service (F1 según [19-v2-demo-azure.md](19-v2-demo-azure.md)); la APK es una TWA de Bubblewrap con `startUrl: "/"` y `fallbackType: customtabs` ([android/twa-manifest.json](../../android/twa-manifest.json)).

### 1.2 Identidad: global, con pertenencias por barbería (confirmado)
| Concepto | Dónde | Alcance |
|---|---|---|
| Cuenta (correo único, contraseña, `rol_plataforma`) | tabla `usuario` ([V1](../../backend/src/main/resources/db/migration/V1__esquema_inicial.sql), [V101](../../backend/src/main/resources/db/migration/V101__identidad_membresias.sql)) | **Global**: una persona = una cuenta en toda la plataforma |
| Personal (`PROPIETARIO`, `ENCARGADO`, `BARBERO`) | `membresia (negocio_id, usuario_id)` única por negocio ([V101](../../backend/src/main/resources/db/migration/V101__identidad_membresias.sql)) | Por barbería; solo por invitación ([05-roles-permisos.md](05-roles-permisos.md) §1) |
| Cliente | `cliente` (ficha con RLS FORCE, `UNIQUE (negocio_id, usuario_id)`) e índice `vinculo_cliente` ([V102](../../backend/src/main/resources/db/migration/V102__ficha_cliente.sql), [V106](../../backend/src/main/resources/db/migration/V106__vinculo_cliente_activo.sql)) | Por barbería; nunca concede permisos de personal |

El rol efectivo se calcula **en cada petición** según el negocio de la ruta: membresía activa → rol de personal; si no, ficha activa → `CLIENTE`; si no, **sin rol** ([AuthService.java, `principal`](../../backend/src/main/java/pe/barberturno/auth/AuthService.java)). La cabecera `X-BT-Papel: CLIENTE` solo reduce privilegios (V2-DA en [07-decisiones.md](07-decisiones.md)). Por tanto, **Google debe identificar la cuenta global y no tocar membresías ni fichas**: los roles de cada barbería se conservan por construcción.

### 1.3 Rutas y comportamiento
| Ruta | Archivo | Comportamiento observado en el código |
|---|---|---|
| `/` | [shell.routes.ts](../../frontend/src/app/shell.routes.ts) | Sin sesión → `/ingresar`. Es también la entrada de la APK y de la PWA (`start_url: "/"`). |
| `/ingresar` | [ingresar.html](../../frontend/src/app/features/auth/ingresar.html), [ingresar.ts](../../frontend/src/app/features/auth/ingresar.ts) | Correo, contraseña, «Ingresar», «Crear cuenta» (pasa `returnUrl`). Valida `returnUrl` relativo (no `//`). No muestra en qué barbería ni qué se está reservando. |
| `/registro` | [registro.html:7-13](../../frontend/src/app/features/auth/registro.html#L7-L13), [registro.ts](../../frontend/src/app/features/auth/registro.ts) | Solo hay formulario si `returnUrl` empieza por `/n/{slug}`. Si no, muestra el aviso y **solo** «Ya tengo una cuenta». |
| `POST /api/n/{slug}/registro` | [RegistroNegocioController.java](../../backend/src/main/java/pe/barberturno/auth/RegistroNegocioController.java), [AuthService.registrar](../../backend/src/main/java/pe/barberturno/auth/AuthService.java) | Crea cuenta y ficha en una transacción. Correo existente → `CORREO_DUPLICADO`. No hay registro global (V2-DA-47). |
| `/n/{slug}/reservar` | [negocio.routes.ts](../../frontend/src/app/features/negocios/negocio.routes.ts), [reserva.store.ts:233-240](../../frontend/src/app/features/reservar/reserva.store.ts#L233-L240) | Público, sin guard. Al confirmar sin sesión guarda la selección en `sessionStorage` y navega a `/ingresar?returnUrl=…`; al volver la restaura y revalida ([reserva.store.ts:325-372](../../frontend/src/app/features/reservar/reserva.store.ts#L325-L372)). Franja ocupada → «La franja ya no está disponible…» y vuelve al paso de horas. |
| Barbería inexistente o suspendida | [negocio-vista.ts](../../frontend/src/app/features/negocios/negocio-vista.ts) | Única acción: «Ir a mis barberías» (exige sesión; un visitante acaba en `/ingresar`). |
| `/invitacion/:token` | [aceptacion.ts](../../frontend/src/app/features/gestion/aceptacion.ts), [aceptacion.html](../../frontend/src/app/features/gestion/aceptacion.html) | Muestra barbería, rol y correo enmascarado; «Ingresar» o «Crear cuenta y aceptar» (correo fijado por la invitación). Inválida → «Ir a mis barberías». Otra cuenta → `INVITACION_OTRA_CUENTA`. |
| `/negocios` | [negocios.ts](../../frontend/src/app/features/negocios/negocios.ts) | Sin relaciones: «Todavía no pertenece a ninguna barbería. Si recibió una invitación, ábrala desde su enlace.» Sin otra acción. |
| `POST /api/n/{slug}/clientes/alta` | [ClienteController.java:35](../../backend/src/main/java/pe/barberturno/customers/ClienteController.java#L35), [ClienteAltaService.java](../../backend/src/main/java/pe/barberturno/customers/ClienteAltaService.java) | Existe y crea la ficha propia de una cuenta ya autenticada. **Ningún archivo del frontend lo llama.** |

### 1.4 Problemas
| # | Problema | Evidencia | Grado |
|---|---|---|---|
| P1 | `/registro` sin barbería es una pantalla sin salida: el aviso no ofrece cómo abrir la página de la barbería. | [registro.html:7-13](../../frontend/src/app/features/auth/registro.html#L7-L13) | Confirmado |
| P2 | La APK, la PWA y la URL general abren en `/ingresar` sin contexto, así que cualquier cliente nuevo que instale la app y pulse «Crear cuenta» cae en P1. | `startUrl: "/"`, [shell.routes.ts](../../frontend/src/app/shell.routes.ts) | Confirmado |
| P3 | **Una cuenta existente no puede hacerse cliente de otra barbería desde la web.** El registro responde `CORREO_DUPLICADO`; si ingresa, su rol en esa barbería es nulo y `ReservaService.crear` rechaza con «Solo puede reservar para usted.» ([ReservaService.java:88-90](../../backend/src/main/java/pe/barberturno/reservations/ReservaService.java#L88-L90)), porque el frontend nunca llama a `clientes/alta`. Tampoco aparece en `/negocios`. | Lectura de código | Confirmado en el código; **no reproducido en ejecución** |
| P4 | Barbería no encontrada, suspendida, invitación inválida y «Sin acceso» solo ofrecen «Ir a mis barberías», que no sirve sin sesión. | [negocio-vista.ts](../../frontend/src/app/features/negocios/negocio-vista.ts), [aceptacion.html](../../frontend/src/app/features/gestion/aceptacion.html), [sin-acceso.ts](../../frontend/src/app/features/negocios/sin-acceso.ts) | Confirmado |
| P5 | `/ingresar` y `/registro` no recuerdan al usuario qué está reservando ni en qué barbería. | Plantillas citadas | Confirmado |
| P6 | Un cliente web sin WhatsApp que olvida su contraseña depende de que la barbería se la restablezca, y no se puede si su cuenta está en otras barberías (V2-RN-16, [06-flujos.md](06-flujos.md) §3). No hay correo (P2-04). | Documentación | Confirmado (diseño vigente) |
| P7 | El registro pide seis campos, con contraseña doble, justo antes de confirmar. | [registro.html](../../frontend/src/app/features/auth/registro.html) | Confirmado; el impacto en la conversión es una suposición |

Lo que ya está bien y se conserva: consulta pública de servicios, profesionales y franjas; la identificación al final; la conservación de la selección; la revalidación de la franja en el servidor con el protocolo de bloqueos; la validación de `returnUrl`.

---

## 2. Comparativa de otras plataformas
Consultado el 28/11/2026. **Documentado** = lo dice una página oficial. **No verificado** = no lo encontré en fuentes oficiales legibles. **No observé las aplicaciones en uso** (no se crearon cuentas ni se hicieron reservas): todo lo que sigue es documentación o texto comercial oficial.

| Aspecto | Fresha | Booksy | AgendaPro | Square Appointments |
|---|---|---|---|---|
| Consultar servicios y horarios sin sesión | Documentado: cualquiera puede ver servicios y disponibilidad sin iniciar sesión [F1] | Documentado: el perfil público muestra servicios, precios, disponibilidad y botón de reserva [B1] | Documentado en parte: servicios y profesionales visibles en el sitio [A2] | Documentado: sitio y enlace de reserva [S1] |
| Cuándo se identifica | Documentado: hace falta una cuenta de cliente «para reservar y confirmar» [F1]; el paso exacto no está documentado | Documentado: para completar la reserva hay que introducir y **verificar** los datos de contacto, para evitar reservas falsas y ausencias [B1] | Texto comercial: reserva «sin necesidad de inicio de sesión» [A1] | Documentado: la reserva crea automáticamente una cuenta de cliente; pide nombre, apellido, teléfono y correo [S2][S3] |
| Acceso con Google, correo o códigos | Documentado **solo para cuentas de negocio y equipo**: «Continue with Google/Apple», código de 4 dígitos por correo o móvil y *passkeys* [F2][F3]. Para clientes: no verificado | No verificado (el centro de ayuda devolvió 403) | No verificado | No verificado (no se menciona un código) |
| Clientes y personal separados | Documentado: cuenta de cliente frente a cuenta de equipo que «se une» a un negocio por invitación [F3] | Documentado: dos aplicaciones, Booksy (clientes) y Booksy Biz (negocio) [B2] | Documentado: panel y aplicación «AgendaPro Business»; no hay aplicación de clientes verificada [A2] | Documentado: panel para el personal con permisos; el cliente solo usa el sitio [S1] |
| Página pública y enlace | Documentado: perfil en el marketplace, enlaces directos y botones en Instagram y Facebook [F1] | Documentado: «Your Booksy profile is your public business page»; se reserva **por navegador** con el enlace, sin la app [B1][B2] | Documentado: enlace del sitio desde el panel, Instagram, Facebook, WhatsApp e *iframe* [A2] | Documentado: URL del flujo, botón «Book Appointment» e inserción [S1] |
| Reservar con Google (Search/Maps) | Documentado [F4] | Texto comercial [B3] | Documentado, incluido **Perú**; el clic lleva al sitio de AgendaPro [A3] | Documentado, con limitaciones [S4] |
| Móvil | Aplicación y web [F1] | Aplicaciones iOS y Android; también web [B2] | Aplicación del negocio; acceso «desde cualquier dispositivo» [A1] | Web |

**«Iniciar sesión con Google» no es «Reservar con Google».** El primero es un método de identificación (OpenID Connect) que la aplicación integra en su propio acceso. El segundo (*Reserve with Google*) es un programa de **socios de reservas**: el botón «Reservar» aparece en la ficha de Google Business Profile, en Search y en Maps, y lleva al sistema del proveedor. Exige integración como proveedor y que la ficha coincida en nombre y dirección [G7][A3][S4]. BarberTurno no es proveedor: para las primeras barberías basta con **añadir el enlace propio `/n/{slug}` a su ficha de Google**, como permite Google («You can also add your own link to your Business Profile») [G7].

**Conclusiones:**
- Todas permiten explorar sin cuenta y la que lo documenta (Fresha) pide la identidad al confirmar, como BarberTurno.
- La distribución se basa en **la página pública y su enlace**, no en registrarse primero en la plataforma. Esto respalda que el registro nazca en la página de la barbería (V2-DA-47) y que la URL general lleve a ella en lugar de bloquear.
- Booksy justifica la verificación de los datos de contacto por las reservas falsas y las ausencias. Google aporta un correo verificado sin coste ni proveedor de correo. Un código por SMS o WhatsApp verificaría el teléfono, pero hoy no es viable (WhatsApp solo en Sandbox).
- La separación cliente/personal de la competencia (aplicaciones o cuentas distintas) es más rígida que la de BarberTurno (una identidad, varios papeles). La de BarberTurno es mejor para el caso «barbero en un negocio, cliente en otro» y ya está resuelta con el selector de papel ([papel-dialogo.ts](../../frontend/src/app/features/negocios/papel-dialogo.ts)).

---

## 3. Recomendación

### 3.1 Recorrido
Se acepta la hipótesis **con dos ajustes**:

**Página de la barbería → servicio → profesional o «cualquiera disponible» → fecha y hora → Confirmar → identificación (Google o correo) → solo si faltan: teléfono y aceptación de la barbería → reserva creada.**

- **Ajuste 1: completar datos y confirmar son un solo paso.** El botón final es «Guardar y confirmar reserva». Así no se añade un clic.
- **Ajuste 2: siempre hay una salida.** Toda pantalla de error o de falta de contexto ofrece al menos una acción que funciona sin sesión.
- **Sin reserva de invitado** (sin cuenta) por ahora: «Mis citas», cancelar y reprogramar (RN-07) y el límite de reservas activas necesitan una identidad. Google reduce el coste de identificarse casi tanto como la reserva sin cuenta.
- **Sin directorio público de barberías** por ahora: con pocas barberías aporta poco y expone negocios que quizá no quieren aparecer. La URL general ayuda a abrir la barbería por su enlace y recuerda la última usada (decisión D6).

### 3.2 Google: integración recomendada
**Spring Security OAuth2 Client (`oauth2Login`), flujo *Authorization Code* en el servidor, con `state`, PKCE y `nonce`, solo los alcances `openid email profile`.** El botón de la SPA es un enlace normal a `/oauth2/authorization/google`. El *callback* de Spring valida el ID token, busca la identidad externa y emite la misma cookie `BT_SESION` que el login actual.

Motivos frente al botón de Google Identity Services (GIS) en el navegador:
| Criterio | Servidor (recomendado) | GIS en la SPA |
|---|---|---|
| Navegador, PWA instalada y TWA | Una sola redirección completa, igual en todas | Popup o FedCM según el navegador; Google indica que en iOS hace falta el modo redirección por ITP [G5]. Dos rutas que probar |
| CSP y scripts de terceros | Sin cambios en la CSP | Habría que abrir `script-src`, `frame-src`, `connect-src` y `style-src` a Google |
| Validación del token | `OidcIdTokenDecoderFactory` de Spring: firma (JWKS), `iss`, `aud`, `exp` y `nonce` | Implementación propia con la biblioteca de Google |
| Conservar la selección | Ya resuelto por `sessionStorage` (la redirección vuelve a la misma pestaña) | No hace falta |
| Inconvenientes | Recarga completa; secreto de cliente en Azure; la cookie del `state` debe ser `SameSite=Lax` | Sin recarga; One Tap |

GIS con FedCM (One Tap) queda como mejora *Could* de la fase 2.

### 3.3 Reglas de identidad y vinculación
Clave estable: **`(proveedor = GOOGLE, sujeto = sub)`**. Google: «only use the … `sub` field as the unique identifier», «it is unique among all Google Accounts and never reused» y «don't use email address as an identifier» [G2].

| Caso al volver de Google | Qué hace BarberTurno |
|---|---|
| A. `sub` ya vinculado | Inicia sesión si la cuenta está activa (si no, mensaje genérico, igual que el login). No cambia el correo local aunque cambie el de Google. |
| B. `sub` nuevo y ninguna cuenta con ese correo | Exige `email_verified = true`. **No crea la cuenta todavía:** guarda un «registro pendiente» firmado (cookie `HttpOnly`, 10 min: `sub`, correo, nombre) y pide teléfono y aceptación **en la página de una barbería** (V2-DA-47 y `CHECK usuario_cliente_completo`). Fuera de una barbería: «Abra la página de su barbería para crear su cuenta», con el campo de enlace. |
| C. `sub` nuevo y **ya existe una cuenta con ese correo** | **No se vincula automáticamente.** Se pide **una vez la contraseña de BarberTurno** para vincular (con el mismo límite de intentos y bloqueo que el login). |
| C′. Igual que C, pero la persona no recuerda la contraseña | Solo si Google es **autoritativo** para ese correo (`email_verified` y además `@gmail.com` o `hd` presente [G2]) **y** la cuenta no tiene membresías ni `ADMIN_PLATAFORMA`: se vincula, **se anula la contraseña anterior y se cierran las demás sesiones** (`token_version + 1`), y se audita. En otro caso: «Pida a su barbería que restablezca su acceso» (flujo actual). Pendiente de D5. |
| D. Con sesión iniciada, «Vincular Google» desde Perfil | La prueba es la sesión. Si ese `sub` ya está en otra cuenta → 409 `IDENTIDAD_YA_VINCULADA`, sin revelar cuál. |

**Por qué no basta con que coincida el correo:** BarberTurno **nunca ha verificado los correos** (el registro no envía códigos y no hay proveedor, P2-04). Cualquiera puede haber creado una cuenta con el correo de otra persona y una contraseña propia. Si Google se vinculara solo por coincidencia, la víctima usaría una cuenta cuya contraseña conoce el atacante (*pre-account takeover*). La prueba de contraseña (C) lo evita. La anulación de la contraseña previa (C′) también lo evita, porque expulsa al atacante. Además, Google advierte que `email_verified` no garantiza el control actual de un correo que no sea de Gmail ni de Workspace [G2].

**Permisos:** Google solo responde «quién es». Membresías, fichas y rol de plataforma no cambian. El personal puede usar Google (D7), pero **`ADMIN_PLATAFORMA` sigue solo con contraseña** y no admite C′.

**Recuperación y alternativa:** correo y contraseña siguen disponibles siempre. Si Google falla o se cancela, se vuelve a `/ingresar` con la selección intacta. Una cuenta solo con Google no puede desvincularse sin fijar antes una contraseña (para que nadie se quede sin acceso). Fase 2: en la pantalla de contraseña olvidada, «¿Su correo es de Gmail? Entre con Google» (resuelve parte de P6 sin proveedor de correo).

### 3.4 Compatibilidad
| Entorno | Expectativa | Fuente o grado |
|---|---|---|
| Chrome, Edge y Firefox (escritorio y Android) | Compatible: es una navegación normal | Documentado [G5] |
| Safari en iOS | Compatible con la redirección | Documentado [G5] |
| **APK TWA** | La TWA **es Chrome**, no un WebView: la página de Google se abre con la barra de origen externo y vuelve a la app. Google admite Chrome Custom Tabs y prohíbe los WebView [G5][G4] | Documentado para Custom Tabs; **la TWA no tiene documentación específica** (la FAQ de TWA dio 404). **Probar en un dispositivo** |
| PWA instalada en Android | Navegación fuera del ámbito en la interfaz del navegador y regreso | Suposición; probar |
| PWA en la pantalla de inicio de iOS | Riesgo conocido de que la redirección salga a Safari y la cookie quede allí | Suposición; probar. Alternativa: correo y contraseña |
| WebView de terceros (navegador interno de Instagram, Facebook o WhatsApp) | **Google bloquea el acceso** («disallowed_useragent») [G4][G5] | Documentado. Hay que detectarlo y mostrar «Abra este enlace en Chrome o use su correo». Importa porque los enlaces se compartirán por Instagram y WhatsApp |

---

## 4. Recorridos por caso
| Caso | Comportamiento propuesto |
|---|---|
| URL general o APK sin barbería | Visitante: página de inicio con «Abrir mi barbería» (pegar enlace o nombre corto), «Volver a {última barbería}» si se recuerda, «Ingresar» y «Continuar con Google». Con sesión: `/negocios` como hoy. |
| Usuario nuevo desde la barbería | Elige la hora → Confirmar → «Continuar con Google» → vuelve → «Para reservar en {Barbería} solo falta su teléfono» → «Guardar y confirmar reserva». Con correo: el registro actual, con el resumen de la reserva visible. |
| Usuario existente desde la barbería | Confirmar → Google (caso A) o correo → vuelve con la selección → si no tiene ficha en esa barbería: «Es la primera vez que reserva en {Barbería}» con la aceptación (D4) → `clientes/alta` + crear la reserva. **Requiere corregir P3.** |
| Misma persona en varias barberías | Una cuenta y una ficha por barbería. La primera reserva en cada una crea su ficha con el paso anterior. `/negocios` lista todas. |
| Cliente en un negocio, trabajador en otro | Sin cambios: el rol sale de la ruta. En su propio negocio, si es personal y cliente, el selector de papel actual. Google no altera nada. |
| Invitación | «Continuar con Google»: si el correo verificado de Google coincide con el invitado → se crea o vincula la cuenta y se acepta. Si no: «Esta invitación es para j•••@gmail.com. Elija esa cuenta de Google o ingrese con su correo.» Con cuenta existente del mismo correo → caso C. |
| Invitación inválida, caducada o usada | Mensaje actual más «Pida un enlace nuevo a la barbería» y la acción «Ir al inicio» (sin sesión) o «Ir a mis barberías» (con sesión). |
| Barbería inexistente | «No encontramos esa barbería. Revise el enlace o pida uno nuevo.» Acciones: «Abrir otra barbería» (campo de enlace) e «Ir al inicio». |
| Barbería suspendida | «Esta barbería no acepta reservas por ahora.» Acciones: «Ver mis citas» (con sesión y ficha) e «Ir al inicio». |
| Cancelación en Google o error | Vuelve a `/ingresar?…` con «No se completó el acceso con Google. Inténtelo de nuevo o ingrese con su correo.» La selección sigue en `sessionStorage`. |
| Conservar la selección | Mecanismo actual (`guardarSeleccion` y `restaurar`), válido también con la redirección a Google porque se vuelve a la misma pestaña y origen. El `returnUrl` viaja dentro de la petición de autorización guardada en el servidor (cookie firmada), no reflejado sin validar. |
| La hora se ocupa mientras se identifica | El servidor revalida con bloqueos y responde `FRANJA_NO_DISPONIBLE`. Se conservan servicio, profesional y fecha, se recargan las horas y se muestra: «Esa hora se ocupó mientras ingresaba. Elija otra: estas siguen libres.» Ya existe. Solo cambia el texto. |
| Sin almacenamiento (`sessionStorage` bloqueado) | Mensaje actual: «El navegador no permite conservar la selección. Vuelva a elegirla tras ingresar.» |

---

## 5. Pantallas, botones y textos
Criterios: móvil a una columna, con la acción principal en la barra inferior fija, como el paso de confirmación actual. En escritorio, dos columnas: resumen de la reserva y acceso. «Continuar con Google» con el logotipo «G» oficial sin alterar y al menos tan visible como las demás opciones [G3]. Se mantiene el «usted» actual.

**5.1 Sustituye al aviso de `/registro` sin barbería**
> **Crear cuenta**
> Las cuentas de cliente se crean desde la página de su barbería, para que sus citas queden en el lugar correcto.
> [Campo: «Enlace o nombre de su barbería» · ej. barberturno…/n/mi-barberia] **[Abrir barbería]**
> ¿Recibió una invitación para trabajar en una barbería? Ábrala desde el enlace que le enviaron.
> [Ya tengo una cuenta] · [Continuar con Google]

**5.2 `/ingresar` (con contexto de reserva)**
> Tarjeta: **Reservando en {Barbería}** · {Servicio} · {sáb 30 nov, 10:00} · con {Profesional | cualquiera disponible} · [Cambiar]
> **[G Continuar con Google]**
> — o con su correo —
> Correo · Contraseña · **[Ingresar]**
> ¿No tiene cuenta? [Crear cuenta con su correo]

Sin contexto, igual pero sin la tarjeta y con el subtítulo «Acceda a sus citas y a su barbería».

**5.3 Completar datos (cuenta nueva con Google)**
> **Un último paso para reservar en {Barbería}**
> {Nombre de Google} (editable) · {correo enmascarado}
> Teléfono (9 dígitos) — «La barbería lo usará para avisarle de su cita.»
> ☐ Acepto el aviso de privacidad · [Leer el aviso]
> **[Guardar y confirmar reserva]** · [Usar otra cuenta]

**5.4 Primera reserva en otra barbería (cuenta existente)**
> **Es la primera vez que reserva en {Barbería}**
> Compartiremos con {Barbería} su nombre y teléfono para gestionar sus citas.
> ☐ Acepto (si se aprueba D4) · **[Confirmar reserva]**

**5.5 Vincular con una cuenta existente (caso C)**
> **Ya tiene una cuenta con a•••@gmail.com**
> Escriba su contraseña de BarberTurno una vez para entrar también con Google.
> Contraseña · **[Vincular y continuar]**
> [No recuerdo mi contraseña] → C′ si procede: «Podemos vincular Google y desactivar su contraseña anterior. Se cerrarán sus otras sesiones.» [Vincular con Google] · si no: «Pida a su barbería que restablezca su acceso.»

**5.6 Navegador interno no compatible**
> «Google no permite iniciar sesión desde este navegador. Abra el enlace en Chrome o Safari, o ingrese con su correo.» [Copiar enlace] · [Ingresar con correo]

**5.7 Página de inicio sin sesión (`/`, APK y PWA)**
> **Reserve su turno**
> [Volver a {Barbería} →] (si se recuerda)
> [Campo enlace o nombre] **[Abrir barbería]**
> [Ingresar] · [Continuar con Google]
> Pie: Privacidad · «¿Tiene una barbería? Contáctenos» (D6)

Esta página también hace falta para Google: la portada de una aplicación pública no puede ser solo un login [G6].

---

## 6. Impacto técnico

### 6.1 Base de datos (migración nueva `V119__identidad_externa.sql`)
- `identidad_externa (id, usuario_id FK, proveedor CHECK IN ('GOOGLE'), sujeto varchar(255), correo_proveedor varchar(254), creado_en, ultimo_uso_en)` con `UNIQUE (proveedor, sujeto)` y `UNIQUE (usuario_id, proveedor)`. Tabla de plataforma sin RLS, como `membresia` (V2-DA-24); solo DML para el rol de la aplicación.
- `usuario.password_hash` pasa a admitir `NULL` (cuenta solo con Google). El login trata `NULL` con el mismo rechazo genérico y el mismo coste de tiempo (`hashFicticio`).
- Sin cambios en `membresia`, `cliente` ni `vinculo_cliente`. El `CHECK usuario_cliente_completo` se respeta porque la cuenta se crea al completar los datos.
- Auditoría de vinculación y desvinculación en la auditoría de plataforma existente (V109).

### 6.2 Backend
- Dependencia `spring-boot-starter-security-oauth2-client` (verificar coordenadas y versión en la documentación oficial de Boot 4.1 antes de fijarla, CLAUDE.md).
- `oauth2Login` con un `AuthorizationRequestRepository` **en cookie** firmada (`HttpOnly; Secure; SameSite=Lax`, 5 min), porque la sesión es `STATELESS`. `Lax` es necesario porque el *callback* llega desde accounts.google.com. `BT_SESION` sigue `Strict`: la carga del documento tras la redirección no la envía, pero las llamadas XHR de la SPA sí (probarlo).
- Manejador de éxito → casos A–D → emite `BT_SESION` y el CSRF nuevo como `AuthController.respuesta`, o el «registro pendiente», y redirige a una ruta de la SPA con un código de resultado (`ok`, `completar`, `vincular`, `cancelado`, `error`). Manejador de fallo → `cancelado` o `error`. `returnUrl` solo relativo (`/`, no `//`).
- Endpoints nuevos (todos con CSRF salvo los de Spring): `GET /api/auth/proveedores` (oculta el botón si `BT_GOOGLE_HABILITADO=false`), `GET /api/auth/google/pendiente`, `POST /api/n/{slug}/registro/google`, `POST /api/auth/google/vincular`, `POST /api/invitaciones/{token}/registro/google`, `DELETE /api/auth/google`. Errores nuevos: `IDENTIDAD_YA_VINCULADA`, `CORREO_NO_VERIFICADO`, `VINCULACION_REQUERIDA`.
- Logs: solo el `id` de usuario, nunca `sub`, correo, tokens ni códigos (AGENTS.md §8).
- Configuración: `BT_GOOGLE_CLIENT_ID`, `BT_GOOGLE_CLIENT_SECRET` y `BT_GOOGLE_HABILITADO` en las App Settings de Azure y en `.local/barberturno.env` (nunca en Git).

### 6.3 Frontend
- Fase 0: llamar a `clientes/alta` en el paso «primera vez en esta barbería»; textos y acciones de §5.1, §5.4 y P4; tarjeta de contexto en `/ingresar` y `/registro`; página de inicio sin sesión.
- Fase 1: botón «Continuar con Google» (enlace), ruta `/acceso/google` que interpreta el resultado, pantallas §5.3, §5.5 y §5.6, «Cuentas vinculadas» en Perfil. Ninguna regla de identidad en el cliente: el servidor decide el caso.

---

## 7. Configuración externa (no se resuelve en código)
**Google Cloud (Google Auth Platform):** proyecto; *Branding* con nombre, correo de soporte, página de inicio y URL de privacidad (`/privacidad` ya existe); *Audience* «External», en estado **Testing** durante el piloto (máximo 100 usuarios de prueba, sin verificación [G6]) y después **In production**; *Data access* solo con `openid`, `email` y `profile`; cliente OAuth de tipo «Web application» con la URI de redirección `https://{host}/login/oauth2/code/google` (y la de desarrollo en `localhost:8081`). Google recomienda que las aplicaciones públicas verifiquen la marca: dominio propio verificado en Search Console, una portada que no sea solo un login y la privacidad enlazada [G6]. Sin verificación, la pantalla muestra el dominio en lugar del nombre de la aplicación [G6].
**Riesgo a comprobar:** el host actual es un subdominio de `azurewebsites.net`, que no es un dominio propio. No he verificado si Google acepta verificar la marca sobre él. Lo prudente es un **dominio propio**, lo que puede exigir subir el plan F1 de App Service (no verificado) → decisión D2.
**Azure:** App Settings de §6.2 (o referencias a Key Vault); HTTPS ya forzado; `forward-headers-strategy` ya configurado para que Spring construya la URI `https`.
**Android:** la TWA no necesita cambios para el flujo de servidor. Si cambia el dominio, hay que regenerar `assetlinks.json` y la TWA (V2-DA-102).

---

## 8. Plan por fases
| Fase | Contenido | Clase (CLAUDE.md) | Requiere |
|---|---|---|---|
| **0 · Mínima** | Corregir P3 (alta de la ficha al reservar en otra barbería) con sus pruebas; sustituir P1 y P4 por salidas útiles; tarjeta de contexto (P5); texto de la franja ocupada; página de inicio sin sesión (P2) | Crítica (P3 toca la reserva), el resto Simple | P3 encaja en el freeze como defecto (reproducirlo primero). La página de inicio es nueva → D1 |
| **1 · Google** | V119; OAuth2 Client y casos A–D; registro con Google en barbería e invitación; pantallas §5.3–5.6; Perfil «Cuentas vinculadas»; configuración en Testing con barberías piloto → producción | Crítica (autenticación) → revisión de Gemini | D1, D2, D3, D5 y D7; configuración externa |
| **2 · Posterior** | «¿Gmail? Entre con Google» como recuperación; desvincular; GIS/FedCM y One Tap (*Could*); verificación de marca con dominio propio; QR del enlace para el mostrador; código por WhatsApp para verificar el teléfono cuando haya producción; *Reserve with Google* solo si algún día BarberTurno se integra como proveedor (descartado para el MVP) | Variable | Decisiones aparte |

No doy plazos cerrados. A modo orientativo, la fase 0 son días y la fase 1 una o dos semanas de un desarrollador, con las pruebas de compatibilidad en dispositivos.

---

## 9. Pruebas necesarias
**Backend (IT con PostgreSQL y `oidcLogin()` de spring-security-test para simular el *callback*):**
- A: `sub` conocido → sesión; cuenta inactiva → rechazo genérico; el correo local no cambia.
- B: `email_verified=false` → `CORREO_NO_VERIFICADO`; registro pendiente caducado o manipulado → rechazo; creación atómica de cuenta, identidad y ficha; dos *callbacks* simultáneos con el mismo `sub` → una sola cuenta (`UNIQUE`).
- C: contraseña correcta → vincula; incorrecta → cuenta los intentos y bloquea a los 5, como el login.
- C′: solo con Gmail o `hd`, sin membresías ni `ADMIN_PLATAFORMA`; anula la contraseña, sube `token_version` (las demás sesiones caen) y audita.
- D: `sub` en otra cuenta → 409 sin revelar cuál.
- Seguridad: `state` ausente, alterado, caducado o reutilizado → error; `nonce` incorrecto; `iss` o `aud` ajenos; `returnUrl` absoluto o `//` → se ignora; CSRF en todos los POST; logs sin `sub`, correo ni tokens.
- Permisos: tras entrar con Google, las membresías y fichas de cada barbería se mantienen; el cliente de A sin ficha en B reserva en B solo tras el alta; el rol de personal no se concede nunca; un recurso ajeno → 404.
- Reservas: alta y reserva en otra barbería; franja tomada por otro durante la identificación → `FRANJA_NO_DISPONIBLE` y la selección se conserva; límite de reservas activas.
- Invitación con Google: correo coincidente, distinto y cuenta existente.

**Frontend (unitarias):** sin pantallas sin salida (cada estado de error tiene acción), tarjeta de contexto, restauración de la selección tras `cancelado`, botón oculto si el proveedor está deshabilitado, detección del navegador interno.
**E2E (Playwright):** visitante → selección → Confirmar → redirección a `/oauth2/authorization/google` con el estado guardado (no se automatiza el Google real); flujo de alta en la segunda barbería con correo.
**Manual en dispositivos (matriz):** Chrome Android, PWA instalada en Android, **APK TWA**, Safari iOS, PWA en iOS, Chrome, Edge y Firefox de escritorio, navegadores internos de Instagram y WhatsApp. En cada uno: cuenta nueva, existente, cancelación, varias cuentas de Google en el selector y red lenta.

---

## 10. Decisiones del responsable
| # | Decisión | Recomendación |
|---|---|---|
| D1 | Autorizar fuera del freeze: fase 0 (P3 es un defecto; la página de inicio es nueva) y fase 1 (funcionalidad nueva) | Autorizar la fase 0 ya; la fase 1 tras las decisiones D2 y D3 |
| D2 | Dominio propio para la verificación de marca de Google (coste del dominio y posible cambio de plan de App Service) | Sí, antes de pasar Google a producción; el piloto puede hacerse en Testing |
| D3 | Titular del proyecto de Google Cloud y correo de soporte visible en la pantalla de Google | Una cuenta del proyecto, no personal |
| D4 | Al reservar por primera vez en otra barbería, ¿basta el aviso de privacidad global o se pide aceptación expresa por barbería? (Ley 29733) | Aceptación expresa, una vez por barbería |
| D5 | ¿Permitir C′ (vincular con Google sin la contraseña antigua, anulándola) para cuentas solo de cliente? | **Cerrada el 28/11/2026: fuera de esta fase** (indicación del responsable). Se empieza por vincular desde la sesión o con la contraseña actual |
| D6 | Página de inicio pública: ¿solo «abrir por enlace» y última barbería, o un directorio de barberías? ¿Mostrar «¿Tiene una barbería? Contáctenos»? | Solo enlace y última barbería; contacto sí, si hay un canal |
| D7 | ¿Google también para el personal (barberos, encargados, propietarios)? | Sí; `ADMIN_PLATAFORMA` solo con contraseña |

## 11. Fuentes (consultadas el 28/11/2026)
- [F1] Fresha, «Learn how clients book appointments online»: https://www.fresha.com/help-center/knowledge-base/online-presence/102398-learn-how-clients-book-appointments-online
- [F2] Fresha, «Create a Fresha account as a business owner»: https://www.fresha.com/help-center/knowledge-base/personal-account/483-create-a-fresha-account-as-a-business-owner
- [F3] Fresha, «Create a Fresha account as a team member»: https://www.fresha.com/help-center/knowledge-base/personal-account/101685-create-a-fresha-account-as-a-team-member
- [F4] Fresha, «Get booked on Reserve with Google»: https://www.fresha.com/help-center/knowledge-base/online-presence/101349-get-booked-on-reserve-with-google
- [B1] Booksy, «Booksy Profile»: https://biz.booksy.com/en-us/features/booksy-profile
- [B2] Booksy, «Customer app»: https://biz.booksy.com/en-us/features/customer-app · https://booksy.com/en-us/
- [B3] Booksy, «Marketplace» y «Online booking»: https://biz.booksy.com/en-us/features/marketplace · https://biz.booksy.com/en-us/features/online-booking (el centro de ayuda devolvió 403)
- [A1] AgendaPro, agenda online (CL y MX): https://agendapro.com/cl/agenda-online · https://agendapro.com/mx/agenda-online
- [A2] AgendaPro, «¿Cómo configuro mi sitio web?»: https://ayuda.agendapro.com/es/articles/6126081-como-configuro-mi-sitio-web
- [A3] AgendaPro, «Habilita la reserva de citas a través de Google Search y Maps»: https://ayuda.agendapro.com/es/articles/9663386-habilita-la-reserva-de-citas-a-traves-de-google-search-y-maps
- [S1–S4] Square, artículos 5355, 5399, 8271 y 6567: https://squareup.com/help/us/en/article/5355-set-up-online-booking-with-square-appointments · https://squareup.com/help/us/en/article/5399-invite-customers-to-book-online · https://squareup.com/help/us/en/article/8271-collect-customer-profile-fields-in-online-booking · https://squareup.com/help/us/en/article/6567-reserve-with-google
- [G1] Google Identity Services, visión general e integración: https://developers.google.com/identity/gsi/web/guides/overview · https://developers.google.com/identity/gsi/web/guides/integrate · https://developers.google.com/identity/gsi/web/reference/js-reference
- [G2] Google, «Verify the Google ID token on your server side»: https://developers.google.com/identity/gsi/web/guides/verify-google-id-token
- [G3] Google, guía de marca del botón: https://developers.google.com/identity/branding-guidelines
- [G4] Google, políticas de OAuth 2.0 (WebView incrustados): https://developers.google.com/identity/protocols/oauth2/policies
- [G5] Google, navegadores compatibles: https://developers.google.com/identity/gsi/web/guides/supported-browsers
- [G6] Google Cloud, verificación y marca: https://support.google.com/cloud/answer/13464321 · https://support.google.com/cloud/answer/13464323 · https://support.google.com/cloud/answer/10311615
- [G7] Google Business Profile, reservas con proveedores: https://support.google.com/business/answer/7475773
- [SP] Spring Security 7.2, OAuth2 Login y JWT: https://docs.spring.io/spring-security/reference/servlet/oauth2/login/core.html · https://docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/jwt.html

**No verificado:** los métodos de acceso de los clientes en Fresha, Booksy, AgendaPro y Square; la TWA en la documentación de Google o Chrome; si Google verifica la marca sobre `azurewebsites.net`; si el plan F1 admite dominio propio; la PWA en iOS con redirecciones OAuth.
