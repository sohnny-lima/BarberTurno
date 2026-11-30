# BarberTurno v2 · 24 · Propuesta: rediseño blanco y negro, panel de administración y correcciones de acceso

> **Estado: propuesta · 28/11/2026. No implementada ni autorizada.** Amplía [23-propuesta-acceso-registro-google.md](23-propuesta-acceso-registro-google.md). Todo lo que se construya sale del freeze por entregas y con la autorización del responsable (AGENTS.md §5). No se ha desplegado nada en Azure ni se ha hecho commit de código.
>
> **Prototipo visual (lienzo con 14 pantallas, privado hasta que el responsable lo comparta):** https://claude.ai/artifact/G2VWtKgUnDVtvMJ4waup3z · Fuente y evidencias en `.local/coordinacion/diseno/propuesta-bn-20261128/` (no versionado).

## 0. Resumen
1. **P3 reproducido en ejecución.** Una cuenta que es cliente (o encargado) en la barbería A recibe **403 `PROHIBIDO`** al reservar en B. Tras `POST /api/n/B/clientes/alta` reserva con 201, sin ver datos de A ni cambiar su papel en A. Prueba `SegundaBarberiaIT`: 2/2 en verde contra `barberturno_v2_test` (detalle en §4).
2. **El rediseño no exige rehacer la navegación.** La barra lateral de escritorio, el cajón en celular y la barra inferior del cliente y del barbero ya existen (Copilot). El cambio principal es de tokens y de presentación, y además se añaden tres pantallas nuevas en el panel: Inicio, Citas y Clientes.
3. **Paleta:** negro `#0A0A0A`, blanco `#FFFFFF` y diez grises. El texto gris mínimo es `#6B6B6B` (5,3:1). Los estados usan tonos oscuros con texto o icono. Las referencias usan grises `#9CA3AF` (2,5:1) y verde `#22C55E` (2,3:1), que **no cumplen WCAG AA**, y no se copian.
4. **Panel:** se añaden *Inicio*, *Citas* y *Clientes*; *Equipo* reúne barberos, invitaciones y usuarios; *Reportes* gana ingresos estimados. **Caja** se deja como decisión para una fase posterior, en versión «ligera», y **Comisiones** solo después de la caja. Inventario, cupones, reseñas, fidelización, facturación SUNAT y multisucursal quedan fuera.
5. **TotalBarber** (SaaS peruano, «Creado por supradev») se estudió en su web pública, su directorio y una página pública de reserva, sin crear cuentas ni reservar. Las capturas que envió el responsable coinciden con las de su sección «Demostración». Su panel interno y la prueba de 7 días **no se han explorado**; §2.5 explica cómo hacerlo juntos.

---

## 1. Trabajo en equipo: quién hizo qué
| # | Tarea | Responsable | Estado | Resultado |
|---|---|---|---|---|
| 1 | Coordinación, encargos y contexto compartido | Claude | Hecha | Encargos 166, c005 y g141 en `.local/coordinacion/` |
| 2 | Investigación de TotalBarber: web, directorio y recorrido público | Claude | Hecha (sin panel interno) | §2, capturas en `.local/…/tb-capturas/` |
| 3 | Identidad, P3, Google y conservación de la reserva | **Codex** (166, solo lectura, `gpt-6.1-sol`) | Hecha | Análisis y prueba `SegundaBarberiaIT` |
| 4 | Ejecutar la reproducción de P3 | Claude | Hecha | 2/2 en verde tras dos ajustes de la prueba de Codex (§4) |
| 5 | Impacto del rediseño en el frontend | **Copilot** (c005, solo lectura; eligió GPT-6 Luna) | Hecha | Inventario de estilos, mapa de archivos, pruebas afectadas y 12 entregas |
| 6 | Capturas, comparación de recorridos y accesibilidad | **Gemini** (g141, plan mode, Gemini 3.8 Flash High) | Hecha, con errores | §1.1 |
| 7 | Paleta, componentes y prototipo de 14 pantallas | Claude | Hecha | Lienzo enlazado arriba |
| 8 | Propuesta consolidada (este documento) | Claude | Hecha | — |
| 9 | Revisión cruzada de este documento | **Codex** (167, solo lectura) y **Gemini** (g142, plan mode) | Hecha (28/11/2026) | §1.2 |

Los tres agentes estaban disponibles y se consultaron de verdad: Codex con `codex-cli 0.159.3`, Copilot con CLI 1.0.114 en WSL y Gemini con `agy` 1.5.14. Ninguno modificó archivos del repositorio. El lanzador de Gemini salió con código 3 porque detectó a la vez los registros de Copilot y Codex, no cambios suyos.

### 1.1 Diferencias entre participantes y cómo se resolvieron
| Tema | Posturas | Decisión recomendada |
|---|---|---|
| Datos de TotalBarber | Gemini dio «Plan Pro S/ 40/mes o S/ 400/año», «alta en 3 pasos» y la página `/terminos`; nada de eso coincide con la web consultada | **Se descarta**. Vale lo comprobado en §2: Plus S/ 40, Pro S/ 79.90 y registro en una pantalla |
| Recorrido actual de BarberTurno | Gemini: «todo en una sola pantalla con pestañas» | **Incorrecto**: hoy son 3 pasos (Servicio → Fecha y hora → Confirmar; captura `docs/pruebas/v2-07/capturas/chromium/360-reservar.png`) |
| Tipografía | Gemini: Inter o Geist. Claude: **Figtree**, ya incluida (`@fontsource-variable/figtree` 5.3.0, con cursiva) | Figtree: no añade dependencias y mantiene la identidad. La cursiva en mayúsculas de la referencia se decide en D-2 |
| Barra inferior del cliente | Gemini: ninguna en el recorrido del cliente | Ninguna **mientras reserva** (barra de acción fija); se mantiene en «Mis citas» con sesión, como hoy |
| Tarjeta negra de KPI | Gemini: rompe el equilibrio | Solo una en Reportes, para la cifra principal; en Inicio todas son blancas |
| Accesos directos del Inicio | Gemini: duplican el menú | De acuerdo: se sustituyen por «Requiere atención» y la tarjeta del enlace público |
| Propuesta 23 frente al código | Codex encontró 14 discrepancias (§4.2) | Se corrigen en 23 cuando se apruebe la fase 1 |
| Prueba de Codex | No compilaba (`saveAndFlush`) y el caso del barbero chocaba con el disparador `impedir_reasignacion_barbero` | Claude la ajustó (`save` y caso con encargado). El caso «barbero con perfil en A» queda para la prueba definitiva con datos propios |

### 1.2 Revisión cruzada (28/11/2026)
Las dos revisiones se pidieron y se ejecutaron de verdad, en solo lectura y sin cambios en el repositorio. Las respuestas están en `.local/coordinacion/respuestas/167-v2-acc-revision-24.md` y `gemini/respuestas/g142-v2-ui-revision-24.md`.

| Origen | Hallazgo | Resolución |
|---|---|---|
| Codex 1 (media) | Recuperar **solo** el 409 `CONFLICTO` del alta; continuar si la sesión local da `rol=CLIENTE`, la barbería está disponible y el contexto sigue vigente; no enviar `clienteId` en la reserva propia | Incorporado a E1 |
| Codex 2 (media) | El menú ya reconsulta las relaciones (`barberia-actual.ts:70`); hay que recargar `NegocioActual` y conservar `papel=cliente` sin borrar el borrador al cambiar de papel | Incorporado a E1 |
| Codex 3 (media) | Faltan los casos «barbero con perfil en A», ficha inactiva, alta concurrente y cambio de negocio durante la operación | E1: `SegundaBarberiaIT` (Gemini g143) y pruebas del store |
| Codex 4 (**alta**) | Separar `limpiar()` no basta: el borrador se guarda solo al ir a Ingresar y se borra al restaurarlo | E1 (antes E3): persistir durante el recorrido, borrar al reservar, descartar o caducar; revalidar sin confirmar automáticamente |
| Codex 5 (media) | Conservar el borrador ante un 401 contradice la limpieza total de V2-DA-93 | Excepción limitada al borrador anónimo (sin datos personales, por barbería, con caducidad), registrada como decisión nueva; la limpieza al cerrar sesión o cambiar de cuenta no cambia |
| Codex 6 (media) | Exclusiones concretas de `ngsw-config.json` | E1: `!/oauth2`, `!/oauth2/**`, `!/login/oauth2`, `!/login/oauth2/**` ([sintaxis de Angular](https://angular.dev/ecosystem/service-workers/config#navigationurls)) |
| Codex 7 (media) | El servidor también trata esas rutas como navegación de la SPA (`SpaForwardFilter`) | E1: prefijos reservados en el servidor (cerrados con 401 mientras no haya cliente OAuth) |
| Codex 8 (**alta**) | Caso D: el POST que termina la vinculación debe ser de la misma cuenta, sesión y propósito que la inició | E11: prueba pendiente ligada a usuario, versión de sesión y propósito; se rechazan el cambio de cuenta, la caducidad y la reutilización |
| Codex 9 (baja) | `hashFicticio` para un hash nulo es futuro; §10 mantenía decisiones ya tomadas | Redacción corregida; §10 actualizado |
| Gemini 1 (media) | Confirmada y Completada usaban el mismo símbolo `✓` | Completada pasa a `✔` en círculo, y el chip lleva siempre texto visible |
| Gemini 2 (baja) | `#6B6B6B` sobre `#F2F2F2` da 4,7:1, no 4,8:1 | Corregido |
| Gemini 3 (media) | Servicios, Horarios, Equipo, WhatsApp y Configuración no tenían entrega visual | Se añade E9b (presentación de las pantallas de gestión) |
| Gemini 4 (baja) | El borde `#D4D4D4` de los campos da 1,5:1 sobre blanco (WCAG 1.4.11 exige 3:1) | Borde de controles `#8A8A8A` (3,4:1); `#D4D4D4` solo para separadores decorativos |
| Gemini 5 (media) | Inicio no contemplaba una barbería recién creada | Tarjeta «Para empezar» (servicios, horarios, compartir la página) cuando no hay servicios activos |

---

## 2. TotalBarber: investigación con evidencias (28/11/2026)
Grados: **Probado** (lo recorrí en la web pública), **Visto** (en capturas o texto de su web), **Anunciado** (lo afirma la web y no lo comprobé). No hay código fuente público verificado: la web no enlaza ningún repositorio y no se buscó uno no oficial.

### 2.1 Qué es
- Probado: https://totalbarber.app/ (Next.js). Pie: «Creado por supradev», «© 2026 TotalBarber». Contacto por correo de Gmail y por WhatsApp +51. Facebook, TikTok e Instagram.
- Visto: planes **Prueba gratis** (S/ 0, 7 días, «No requiere tarjeta de crédito»), **Plus** (S/ 40/mes) y **Pro** (S/ 79.90/mes, «Facturación electrónica SUNAT incluida»). Según la tabla, Plus añade barberos ilimitados, 2 sucursales, fidelización, cupones, reseñas y perfil público. Pro añade 4 sucursales, consultas de DNI y RUC, «Calendario Pro», «Caja chica», «Recordatorios WhatsApp» y «Marketing Pro Masivo».
- Visto: la sección «Así luce tu futuro panel» (#demostracion) es una galería de 5 capturas estáticas (`dashboard.png`, `agenda.png`, `pos.png`, `reportes.png` y `reserva-movil2.png`), sin demo interactiva. **Las imágenes del responsable corresponden a esa demo**: la de «Citas» es idéntica a `agenda.png`.
- Visto en `robots.txt`: rutas `/dashboard/`, `/super-admin/`, `/api/` y `/auth/callback`. Se *infiere* un panel de plataforma y un retorno de autenticación externa; **no comprobado**.

### 2.2 Registro del dueño y acceso
- Probado: https://totalbarber.app/auth/register es una sola pantalla: nombre de la barbería, nombre, apellido, documento (DNI), teléfono, correo y contraseña, y el botón «Comenzar gratis». A la derecha muestra el panel de Citas y «7 días gratis, sin tarjeta».
- Probado: https://totalbarber.app/auth/login pide correo y contraseña, con los enlaces «¿Eres cliente de una barbería? Regístrate aquí» y «¿Eres dueño de una barbería? Crea tu espacio gratis». **No vi «Continuar con Google»** en el texto de la página. Hay cuentas de cliente, pero no las probé.
- No comprobado: el asistente posterior al alta (configurar servicios, horarios y equipo).

### 2.3 Cómo llega el cliente y reserva
- Probado: directorio público https://totalbarber.app/barberias con tarjetas de barberías «Verificada», calificación, ciudad y el botón «Agendar». El `sitemap.xml` lista páginas por barbería con el formato `totalbarber.app/{slug}`.
- Probado en una página pública de una barbería real (https://totalbarber.app/ica-elegant), **solo navegando y con todas las peticiones de escritura bloqueadas**:
  - Cabecera negra con logotipo, nombre en cursiva y mayúsculas, calificación (★ y número de reseñas), ciudad, «Citas disponibles» y un corazón de favorito.
  - Pasos: **Servicio → Barbero → Fecha → Tus datos → Confirmar → Pagar**. La imagen 1 del responsable tiene 5 pasos sin «Pagar»: el pago parece configurable por barbería (*no comprobado*).
  - Servicio: tarjetas con descripción larga, duración y precio. Barbero: foto, especialidad, calificación, «Ver perfil» y «Seleccionar». **No vi la opción «cualquier barbero»**. Fecha: calendario mensual. Abajo, un resumen negro fijo («Tu reserva … Total»).
  - Al elegir el día, la disponibilidad se pide con un **POST** (acción de servidor). Mi bloqueo de escrituras lo impidió y no seguí: los pasos «Tus datos», «Confirmar» y «Pagar» **no se vieron**.
- Escritorio frente a celular (probado en la página pública): es el mismo diseño, centrado en una tarjeta de unos 720 px en escritorio y a todo el ancho en el celular. **El panel en celular no se vio.**

### 2.4 Panel (solo por las 5 capturas y el texto de la web)
- Visto: barra lateral blanca con el selector de barbería, «Administrador», la insignia «Plan Pro: 30d rest.» y el elemento activo en una píldora negra. Contiene Inicio, Citas, Punto de Venta, Reportes, Clientes, Equipo, Servicios, Inventario, Comisiones, Cupones, Reseñas y Perfil Público, y abajo Ajustes, Manual de uso, Ver página pública y Cerrar sesión.
- Visto: *Panel de control* (4 KPI del día, «Agenda de hoy», «Accesos directos»), *Citas* (búsqueda, fecha, píldoras de estado, lista con precio y estado), *Ventas e historial* (filtros, tabla de ventas con método de pago, editar y anular) y *Reportes de ingresos* (servicios, productos, comisiones, ganancia neta, tendencia semanal y dona de métodos de pago).
- Anunciado, sin comprobar: agenda que permite «mover citas con un solo clic», cálculo automático de comisiones, «Caja chica», recordatorios de WhatsApp, multisucursal, historial y preferencias del cliente, y uso en el celular (la respuesta de su FAQ no se pudo leer).

### 2.5 Cómo estudiar el panel durante la prueba sin compartir contraseñas
1. **El responsable** crea la cuenta de prueba con su propio correo y datos ficticios de una barbería («Barbería Prueba», servicios inventados). Nunca escribe la contraseña en el chat.
2. Opción A (recomendada): activa **Claude in Chrome** en su navegador con la sesión ya iniciada. Claude recorre el panel en una pestaña nueva, con datos ficticios, sin tocar facturación ni planes, y documenta agenda, citas, clientes, caja, comisiones y reportes.
3. Opción B: el responsable graba la pantalla o hace capturas de cada módulo siguiendo una lista que Claude le prepara.
4. En la página pública **de su propia barbería de prueba**, completar una reserva ficticia para ver «Tus datos», «Confirmar» y «Pagar».

---

## 3. Comparación con BarberTurno
| Aspecto | TotalBarber | BarberTurno hoy | Propuesta |
|---|---|---|---|
| Alta del negocio | Autoservicio con 7 días gratis (probado) | Lo crea el administrador de plataforma y el propietario entra por invitación (V2-DA-47) | Se mantiene; el autoservicio es la decisión D-6 |
| Enlace de la barbería | `totalbarber.app/{slug}` y directorio público | `/n/{slug}`, sin directorio | Inicio público con «Volver a…» y «Abrir otra barbería»; sin directorio por ahora (23 §3.1) |
| Pasos de reserva | 6 pasos y datos antes de confirmar | 3 pasos; la identificación se pide al confirmar y se conserva la selección | Se mantiene el recorrido; cambian la presentación y el arreglo de P3 |
| «Cualquier barbero» | No visto | Sí («Sin preferencia») | Se conserva: es una ventaja |
| Identidad | Cuentas de dueño y de cliente separadas (visto en el login) | Una identidad global con papel por barbería | Se conserva: es mejor para «trabajador aquí y cliente allá». Hay que corregir P3 |
| Agenda | Lista de citas (visto); columnas «anunciadas» | Tabla por día o semana, con filtro de barbero, transiciones, reprogramar y auditoría | Columnas por barbero y un panel lateral de la cita |
| Cobro | Punto de venta con productos, métodos y anular (visto) | Ninguno: solo el precio de referencia | Caja ligera opcional (D-3) |
| Comisiones | Automáticas (anunciado) | No | Solo después de la caja |
| Reportes | Ingresos, comisiones y métodos (visto) | Conteos por estado, servicio y barbero, con Excel | + ingresos estimados, inasistencia, ticket y tendencia |
| WhatsApp | Recordatorios en Pro (anunciado) | Bandeja y bot (Sandbox) | Sin cambios funcionales |
| Accesibilidad | Grises de 2,5:1 y verde de 2,3:1 | Tokens verdes revisados con axe | Paleta propia que cumple AA |

---

## 4. Correcciones de acceso y reservas
### 4.1 P3 reproducido
`backend/src/test/java/pe/barberturno/common/tenancy/SegundaBarberiaIT.java` (fuera del repositorio por ahora: `.local/coordinacion/respuestas/166-SegundaBarberiaIT-verde.java`; registro en `logs/166-repro-verde.log`). Se ejecutó en un worktree desacoplado de `main` (`8956c70`) con `mvn-v2-test.ps1 -Dtest=SegundaBarberiaIT test`, resultado **2/2 OK**. Comprueba lo siguiente, para un cliente de A y para un encargado de A:
- sin ficha en B, `GET /n/B/sesion` devuelve `rol` nulo, y `X-BT-Papel: CLIENTE` no crea ficha ni eleva permisos;
- `POST /n/B/reservas` → **403 `PROHIBIDO`** (lo devuelve `RolNegocioFilter`, no `ReservaService`). Sin CSRF o con un CSRF incorrecto también devuelve 403;
- `POST /n/B/registro` con su correo → 409 `CORREO_DUPLICADO`;
- `POST /n/B/clientes/alta` → 201; a continuación reserva → 201; repetir el alta → 409 `CONFLICTO`;
- las reservas de A no se ven desde B, ni las de B desde A (404). No puede ver la reserva de otro cliente de B (404) ni el equipo de B (403). No se crea ninguna membresía en B y el papel en A no cambia.

**Corrección recomendada (Codex, verificada en el código):** son dos llamadas en secuencia: alta → recargar la sesión local → reserva. No hace falta una transacción conjunta: la ficha puede quedar creada aunque la hora se ocupe. Ante un 409 en el alta, recargar y seguir solo si hay papel de cliente activo, **sin reactivar nunca fichas inactivas**. Si se decide D4 (aceptación expresa por barbería), validarla en Java al dar el alta. El protocolo de bloqueos y la revalidación de la franja no cambian.

### 4.2 Hallazgos nuevos que corrigen la propuesta 23
| Hallazgo (Codex) | Consecuencia |
|---|---|
| `sesion-service.ts:32` llama a `limpiar()` ante un 401 al arrancar, y `NegocioActual.limpiar` borra todas las claves `barberturno.*` | **La selección se perdería** al volver de Google cancelado o con un registro pendiente. Hay que separar el borrador anónimo de la limpieza de identidad. Afecta también al flujo actual por correo si se recarga la página |
| `ngsw-config.json` sirve las navegaciones como si fueran de la SPA | Excluir `/oauth2/**` y `/login/oauth2/**` del service worker, o la PWA y la TWA romperían el retorno |
| El parent Boot 4.1.1 trae **Spring Security 7.1.1**, no 7.2 | Corregir las referencias de 23; el starter es `org.springframework.boot:spring-boot-starter-security-oauth2-client` ([coordenadas de Boot 4.1](https://docs.spring.io/spring-boot/4.1/appendix/dependency-versions/coordinates.html), consultado el 28/11/2026) |
| El repositorio OAuth por defecto usa `HttpSession` | Repositorio propio en cookie, sin serialización Java, que conserve `state`, `nonce` y el verificador PKCE y que se consuma una sola vez |
| `password_hash` es `NOT NULL` en el DDL **y** en `Usuario.java` | Migración más cambio de dominio; el login con hash nulo deberá usar `hashFicticio` (hoy no existe ese caso) |
| `CookieBearerTokenResolver` ignora las cookies fuera de `/api/` | El caso D (vincular desde Perfil) se completa con un POST autenticado y con CSRF, no en el *callback* |
| `AuthController.respuesta` es privado y devuelve JSON | Extraer la emisión de JWT, cookies y XSRF a un servicio compartido |
| Los CHECK de auditoría (V113) no admiten vincular | Ampliarlos en la migración nueva; la libre es V119 (la última es V118) |
| `ResolutorNegocio` no reconoce `/invitaciones/{token}/registro/google` | Actualizar la clasificación de rutas |
| `oidcLogin()` no prueba la firma, el `nonce` ni PKCE | Añadir un proveedor OIDC falso con un *callback* real |
| Mensaje sin C′ | «Para vincular Google necesita su contraseña actual. Pida a su barbería que restablezca su acceso.» `ADMIN_PLATAFORMA` se rechaza al vincular y al entrar con Google |

**C′ (vincular sin contraseña anulando la anterior) queda fuera de esta fase** por indicación del responsable. Los casos A–D funcionan sin él.

### 4.3 Estado de las prioridades del responsable
| Prioridad | Estado |
|---|---|
| Segunda barbería | Reproducido; corrección definida (E1) |
| Trabajador en una y cliente en otra | El servidor ya lo soporta (probado con el encargado). Falta el alta inicial y refrescar `/negocios` y el menú (E1) |
| «Crear cuenta» sin barbería | Pantalla nueva con «Abrir barbería» (E2; prototipo «Inicio público») |
| Arranque de la PWA y la APK | `/` pasa a ser el inicio público (E2); el `start_url` no cambia |
| Conservar la selección durante la identificación | Funciona por correo en la misma pestaña; **es frágil ante un 401 al recargar** (E3) |
| Revalidar la disponibilidad | Ya existe (`reserva.store.ts:168` y `ReservaService` con bloqueos); solo cambia el texto |
| Separación entre negocios | Sin cambios en RLS ni en permisos; las pruebas de E1 lo cubren |
| Google en navegador, PWA y APK | **No probado** en ningún entorno. Matriz en 23 §9; requiere dispositivo |

---

## 5. Mapa de pantallas y navegación
| Rol | Escritorio | Celular y PWA | Pantallas |
|---|---|---|---|
| Visitante | — | Sin barra; acción principal fija abajo | Inicio público (nueva) · Página de la barbería y reserva (3 pasos) · Ingresar o registro con tarjeta de contexto · Privacidad |
| Cliente | Cabecera simple | Barra inferior: Reservar · Mis citas · Mi cuenta (ya existe) | Mis citas (próximas e historial) · Avisos · Perfil (+ «Cuentas vinculadas» con Google) |
| Barbero | Lateral: Agenda · Mi cuenta | Barra inferior: Agenda · Mi cuenta (ya existe) | Mi agenda con «Siguiente» destacado |
| Propietario o encargado | **Lateral blanca con píldora negra:** *Día a día* (Inicio, Agenda, Citas, Clientes) · *Mi barbería* (Servicios, Equipo, Horarios, Reportes, WhatsApp, [Caja]) · abajo Configuración, Ver página pública, cuenta y salir | **Barra inferior nueva:** Inicio · Agenda · Citas · Más (el resto en «Más»); hoy usa solo el menú de hamburguesa | Prototipo: Panel, Citas, Agenda, Reportes, Caja y Panel en el celular |
| Administrador de plataforma | Mismo esqueleto con su propio menú: Negocios | Cajón | Negocios (alta, estado, invitación del propietario, canal de WhatsApp): ya existe; solo cambia la presentación |

Celular, PWA y TWA: áreas seguras con `env(safe-area-inset-*)` en las barras fijas; `theme_color` negro en el manifest, en `index.html` y en `android/twa-manifest.json` (Copilot: hoy son verdes, y lo comprueba `e2e/pwa/movil.spec.ts:214-215, 269`). Los iconos SVG y PNG deben pasar a negro. Objetivos táctiles de 44 px como mínimo (48 px en la acción principal).

## 6. Paleta y componentes
| Variable | HEX | Uso | Contraste |
|---|---|---|---|
| `--bt-negro` | `#0A0A0A` | Acción principal, texto, marca | 19,8:1 sobre blanco |
| `--bt-gris-800` | `#262626` | *Hover* del negro | — |
| `--bt-gris-700` | `#404040` | Texto fuerte en chips | 9,3:1 sobre `#F2F2F2` |
| `--bt-gris-600` | `#525252` | Texto secundario | 7,8:1 |
| `--bt-gris-500` | `#6B6B6B` | Etiquetas; **mínimo para texto** | 5,3:1 (4,7:1 sobre `#F2F2F2`) |
| `--bt-gris-400` | `#A3A3A3` | Iconos inactivos; nunca para texto sobre blanco | 2,5:1 · 7,9:1 sobre negro |
| `--bt-gris-400b` | `#8A8A8A` | Borde de campos y controles | 3,4:1 sobre blanco (WCAG 1.4.11) |
| `--bt-gris-300` | `#D4D4D4` | Separadores decorativos y bordes de chips (nunca el único límite de un control) | 1,5:1 |
| `--bt-gris-200` | `#E5E5E5` | Bordes y líneas | — |
| `--bt-gris-100` | `#F2F2F2` | Relleno de campos y chips neutros | — |
| `--bt-gris-50` | `#F7F7F7` | Fondo de la aplicación | — |
| `--bt-blanco` | `#FFFFFF` | Superficies | — |

| Estado | Texto / fondo / borde | Contraste | Señal no cromática |
|---|---|---|---|
| Pendiente | `#92400E` / `#FEF3C7` / `#FDE68A` | 6,4:1 | ◷ y texto |
| Confirmada | `#0A0A0A` / `#F2F2F2` / `#D4D4D4` | 17,7:1 | ✓ |
| En atención | `#1E40AF` / `#DBEAFE` / `#BFDBFE` | 7,2:1 | ● |
| Completada | `#166534` / `#DCFCE7` / `#BBF7D0` | 6,5:1 | ✔ en círculo, y siempre con texto |
| Cancelada | `#525252` / `#FFFFFF` / `#D4D4D4` | 7,8:1 | ✕ |
| No asistió y error | `#991B1B` / `#FEE2E2` / `#FECACA` (botón de riesgo `#B91C1C`) | 6,8:1 | ! |

Tipografía: Figtree (ya incluida). Títulos de 28 a 40 px con peso 800–850, cuerpo de 16 px, etiquetas de 12 px en mayúsculas con espaciado y cifras con `tabular-nums`. Radios: 12 (controles), 16 (tarjetas pequeñas), 20 (paneles) y 999 (botones y chips). Sombras: solo en la tarjeta flotante pública (`0 12px 32px rgba(10,10,10,.06)`). Foco: contorno de 3 px negro con separación blanca (estándar vigente que comprueban los E2E; corregido el 28/11/2026, antes decía 2 px). Componentes del prototipo: botones primario, secundario, de texto, de riesgo y de Google (con el logotipo oficial, sin alterar); campos con error descrito; chips de estado; píldoras de filtro con conteo; tarjetas KPI; filas de lista; resumen fijo de la reserva; bloques de agenda; estados vacío, de carga (esqueleto) y de error con «Reintentar».

**Aplicación (Copilot):** una única capa `--bt-*` en `tailwind.css` (`@theme` apunta a las variables); `styles.scss` traslada los *overrides* de Material 22; `theme-colors.scss` se regenera en neutro. Archivos con más colores literales: `bandeja.scss` (13), `reservar.scss` (11), `reserva-tarjeta.scss` (8), `shell.scss`, `mis-citas.scss` y `catalogo.scss` (7 cada uno). Pruebas que cambian: `e2e/capturas.spec.ts` (aserciones de color, líneas 49–50, 150 y 870), `layout/shell.spec.ts:209` y `e2e/pwa/movil.spec.ts`. Las auditorías de axe se mantienen sin debilitarlas.

## 7. Imágenes del responsable
| Imagen | Pantalla | Se traslada | No se traslada |
|---|---|---|---|
| 1 | Página pública, paso Servicio (celular) | Cabecera negra con nombre y estado, tarjeta blanca superpuesta, pasos con círculo, tarjetas de servicio con duración y precio | Cursiva en mayúsculas en todo (D-2), etiquetas grises de 2,5:1, «Potenciado por…», paso «Tus datos» antes de confirmar |
| 2 | Reportes de ingresos | 4 KPI, una tarjeta negra para la cifra principal, tendencia | Productos, comisiones y dona de métodos (no hay caja); la curva vacía sin datos |
| 3 | Punto de venta, «Ventas e historial» | Filtros en bloque, tabla con método y anular → **solo si se aprueba la caja ligera** | Ventas de productos, «Consumidor final», identificadores *hash* |
| 4 | Citas | Búsqueda, píldoras de estado (con conteo), lista con precio, estado y chevrón, «Nueva cita» | Nombres en mayúsculas |
| 5 | Panel de control | 4 KPI del día y lista de hoy | «Accesos directos» (duplican el menú) → «Requiere atención» y enlace público |

**Pantallas sin referencia del responsable y, por tanto, provisionales:** inicio público, día y hora, identificación, Mis citas, agenda por columnas, barbero en el celular y panel en el celular. No se dan por definitivas.

## 8. Panel de administración: propuesta
### 8.1 Administrador de la barbería (propietario o encargado)
| Módulo | Qué tenemos | Qué falta | Propuesta | Prioridad |
|---|---|---|---|---|
| Resumen del negocio | Nada; el ADMIN entra en la Agenda | Pantalla y un endpoint de resumen del día | **Inicio**: citas de hoy, atendidas, ingresos estimados, horas libres, lo que sigue, «Requiere atención» y enlace público | Must |
| Agenda | Tabla de día y semana, filtro de barbero, transiciones, reprogramar y auditoría (`features/agenda`) | Vista por columnas | Columnas por barbero, bloqueos visibles, línea «ahora» y panel lateral con acciones. Arrastrar para mover: *Could* | Must |
| Reservas (lista) | `GET /api/reservas` (lo usa la agenda) y Excel de reportes | Lista con búsqueda y conteos | **Citas**: búsqueda por cliente, teléfono o código BT; rango; profesional; píldoras de estado con conteo; paginación | Should |
| Nueva cita | Reserva asistida (`reserva-asistente`) | — | Botón «＋ Nueva cita» en todas las cabeceras, en lugar de un elemento del menú | Must (reubicar) |
| Clientes | Fichas en el servidor (`GET/PATCH /api/clientes/{id}`, `selector-cliente`); Usuarios lista cuentas | Listado de fichas con historial | **Clientes**: lista, ficha con visitas, inasistencias y notas internas | Should |
| Barberos y personal | 4 pantallas: Barberos, Equipo, Invitaciones y Usuarios | Unificarlas | **Equipo** con pestañas: Profesionales · Accesos e invitaciones · Cuentas de clientes | Should |
| Servicios y precios | CRUD completo | — | Solo presentación | Must (visual) |
| Horarios y bloqueos | Editor semanal y bloqueos en lote | Crear un bloqueo desde la agenda | Presentación; «Bloquear este hueco» desde la agenda: *Could* | Must (visual) |
| Caja y cobros | Nada (solo `precio_ref`) | Todo | **Caja ligera**: cobro al completar (monto, método Efectivo / Yape o Plin / Tarjeta / Transferencia, propina), cobro sin cita, anular con motivo y cierre diario por método. Sin productos ni SUNAT | **Decisión D-3** · fase posterior |
| Comisiones | Nada | Requiere cobros reales | Porcentaje por profesional sobre los cobros | Won't ahora |
| Reportes | Conteos por estado, servicio y barbero, y Excel (T-58) | Importes | Ingresos estimados (∑ `precio_ref` de las completadas), tendencia semanal, inasistencia y ticket promedio; los métodos de pago solo con caja | Should |
| WhatsApp | Bandeja y vínculo profesional | — | Presentación; contador en Inicio | Must (visual) |
| Configuración y enlace público | Configuración (propietario) | Copiar enlace y QR | Tarjeta del enlace con «Copiar» y «Código QR» (generado en el cliente, sin servicios externos) | Should |
| Inventario, cupones, reseñas, fidelización, SUNAT, multisucursal | — | — | Fuera de alcance | Won't |

### 8.2 Administrador de la plataforma
Ya existe `/plataforma/negocios`: alta, estado, invitación del propietario y canal de WhatsApp. Propuesta: el mismo esqueleto visual, con una lista de negocios (estado, propietario invitado o activo, última actividad) y **sin acceso a los datos de clientes de cada barbería**. Su acceso sigue siendo solo con contraseña. El registro de dueños en autoservicio con prueba gratuita, como hace TotalBarber, sería una funcionalidad nueva (D-6).

---

## 9. Plan por entregas pequeñas
Reparto vigente: **Copilot implementa** el frontend y las tareas acotadas; **Gemini** escribe pruebas y revisa lo que no escribió; **Codex** hace un repaso breve en solo lectura; **Claude** coordina, ejecuta las pruebas y hace los commits. Nadie aprueba lo suyo. Cada entrega va en su rama `tarea/V2-ACC-…` o `tarea/V2-UI-…` desde `main`, con su PR y el CI en verde, y **sin desplegar** sin autorización.

| # | Entrega | Clase | Implementa · revisa | Requiere |
|---|---|---|---|---|
| E1 | **P3**: alta de la ficha antes de reservar, refrescar sesión, `/negocios` y menú; incorporar `SegundaBarberiaIT` y un E2E cliente A→B | Crítica | Copilot (frontend) · Gemini (pruebas) · Codex (repaso) | D-1 (es corrección); D4 si se pide aceptación por barbería |
| E2 | Salidas útiles: inicio público en `/`, `/registro` sin barbería, errores con acción y tarjeta de contexto | Normal | Copilot · Claude | D-1 |
| E3 | Borrador de reserva resistente a 401 y recargas: **se adelanta a E1** tras la revisión de Codex (hallazgo 4) | Crítica | Copilot · Gemini | — |
| E4 | Tokens blanco y negro, Material, Tailwind, manifest, TWA e iconos | Normal | Copilot · Claude | D-1, D-2 |
| E5 | Esqueleto: lateral con píldora negra y barra inferior del dueño | Normal | Copilot · Gemini (accesibilidad) | E4 |
| E6 | Pantallas del cliente: reserva, identificación y Mis citas | Normal | Copilot · Claude | E4 y E5 |
| E7 | Agenda por columnas y panel lateral | Normal (sin cambios de servidor) | Copilot · Gemini | E5 |
| E8 | Inicio del negocio y endpoint de resumen del día | Normal | Copilot (frontend), Gemini (servidor y pruebas) · Codex | E5 |
| E9 | Citas (lista) y Clientes (lista y ficha) | Normal | Copilot · Gemini | E5 |
| E9b | Presentación de Servicios, Horarios, Equipo, WhatsApp y Configuración (revisión de Gemini, hallazgo 3) | Normal | Copilot · Gemini | E5 |
| E10 | Reportes con ingresos estimados | Normal | Gemini (servidor), Copilot (frontend) · Codex | E5 |
| E11 | Google, fase 1 (casos A–D sin C′, hallazgos de §4.2) | Crítica | Por decidir · Gemini y Codex | D2, D3, E3; pruebas en dispositivo |
| E12 | Caja ligera (+ migración) | Crítica (dinero) | Por decidir | D-3 |

Pruebas por entrega: las afectadas y las nuevas, más lint, test y build del frontend. La suite completa del servidor y los E2E se ejecutan en los puntos de control (E1, E4, E7 y E11).

## 10. Dependencias externas, costes y decisiones pendientes
**Sin coste ni dependencias nuevas:** la paleta, la tipografía (Figtree ya está), el QR (en el cliente), E1–E10.
**Con dependencias externas:** Google (proyecto en Google Cloud, pantalla de consentimiento y cliente OAuth; sin coste, ver 23 §7). Dominio propio para verificar la marca: el coste del dominio y si el plan F1 de App Service admite dominio propio están **sin verificar**.

| # | Decisión del responsable | Recomendación |
|---|---|---|
| D-1 | Salir del freeze por entregas | **Decidida el 28/11/2026:** autorizadas las correcciones de acceso y reservas, y el rediseño por etapas (primero acceso, página pública, reserva e inicio del panel, con capturas para ajustar). Sin push, sin merge a main y sin despliegue todavía |
| D-2 | Títulos de marca: rectos (propuesta) o en cursiva mayúscula como la referencia. En el lienzo se puede probar con el interruptor «titulosCursiva» de *Sistema visual* y *Página de la barbería* | Rectos en el panel; la cursiva, como mucho, en el nombre de la barbería de la página pública |
| D-3 | Caja ligera | **Decidida el 28/11/2026:** caja y comisiones, en una entrega posterior |
| D4 (de 23) | Aceptación expresa al reservar en otra barbería | Sí, una vez por barbería |
| D-5 | Método para estudiar el panel de TotalBarber (§2.5) | Opción A (Claude in Chrome con su sesión) |
| D-6 | Registro de dueños en autoservicio con prueba gratuita | **Pendiente** por decisión del responsable (28/11/2026) |
| D2 y D3 (de 23) | Dominio propio y titular de Google Cloud | Sin cambios |
| D5 (de 23) | C′ | **Cerrada: fuera de esta fase** (28/11/2026) |
