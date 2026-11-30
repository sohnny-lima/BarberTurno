# V2-FN · Inicio público, Citas, Clientes y recuperación de acceso

- **Encargo del responsable (29/11/2026):** completar las cuatro funciones pendientes del rediseño (doc 24, E2 y E9; doc 23, P6) con el sistema A ([27](27-sistema-diseno.md)). Caja y Comisiones siguen fuera.
- **Ramas:** integración `tarea/V2-FN-funciones` (worktree `BarberTurno-fn`), desde la rama del rediseño `tarea/V2-UI-E6-rediseno` (`d0ee062`). Una rama por función: `tarea/V2-FN-recuperacion`, `-citas`, `-clientes` y `-inicio-publico`.
- **Límites:** sin push, sin merge a `main` y sin despliegue en Azure. Las cuatro funciones levantan el freeze solo en lo que se describe aquí.
- **Decisiones:** V2-DA-134 a V2-DA-138 (§6).
- **Estado (29/11/2026):** implementado, probado y revisado en local; evidencias en [`pruebas/v2-fn/`](pruebas/v2-fn/README.md). Pendientes externos en §7.

## 1. Inicio público (`/`)
**Hoy:** `/` redirige a `/ingresar` si no hay sesión, y al inicio del papel si la hay.

**Cambio:**
- **Con sesión:** se mantiene la redirección actual.
- **Sin sesión:** `/` muestra `features/publico/inicio-publico.ts`, solo de presentación y sin API nueva, con estas acciones, por orden:
  1. **Volver a {Barbería}**, si existe `localStorage['barberturno.ultima-barberia']` y `NegocioPublicoApi.consultar(slug)` responde. Lleva a «Reservar» (`/n/{slug}/reservar`). Si la consulta falla, la tarjeta no se muestra.
  2. **Encontrar su barbería:** un campo «Enlace o nombre de la barbería».
     - Acepta el enlace completo o el nombre corto, con la misma lógica que `registro.ts` (`slugDesdeTexto`; se extrae a `core/negocio/slug.ts` para compartirla).
     - Al enviar, consulta `NegocioPublicoApi.consultar(slug)` y navega a `/n/{slug}/reservar`.
     - Si no la encuentra, muestra un error en el campo: «No encontramos esa barbería. Revise el enlace que le dieron.».
  3. **Ingresar** (`/ingresar`) y **Crear cuenta** (`/registro`).
  4. Una explicación breve de cómo funciona: «Pida el enlace a su barbería», «Elija servicio, barbero y hora» y «Reciba la confirmación».
  5. Pie con «Privacidad».
- **Sin directorio público de barberías:** no se listan las barberías registradas ([23](23-propuesta-acceso-registro-google.md) §3.1). Un directorio expondría datos de todos los negocios y es una decisión de negocio (pendiente D-FN-1).
- El `start_url` de la PWA y la TWA sigue siendo `/`, de modo que la app instalada sin sesión abre esta página.
- **Pruebas:**
  - unitarias: tarjeta de retorno con y sin `ultima-barberia`, barbería encontrada, no encontrada y error de red, y enlaces;
  - E2E: visitante en `/` a 390 y 1440 px, buscar una barbería y llegar a reservar.

## 2. Lista de Citas (`/n/{slug}/citas`, ADMIN = propietario o encargado)
Reutiliza `GET /api/reservas`, que ya pagina y filtra por `desde`, `hasta` (obligatorios, máximo 366 días), `barberoId`, `servicioId` y `estado`. **Se añaden dos parámetros opcionales** (V2-DA-135):

| Parámetro | Regla |
|---|---|
| `q` | De 2 a 60 caracteres después de `trim`; en blanco equivale a no indicarlo. Busca sin distinguir mayúsculas en el nombre de la ficha (`cliente.nombre`), en su teléfono y en el código de la reserva. Escapa `%`, `_` y `!` con `like … escape '!'`, igual que `UsuarioAdminService`. **Solo ADMIN:** para BARBERO o CLIENTE responde 403 `PROHIBIDO`. Si es demasiado corto o largo: 400 `VALIDACION`. |
| `fichaId` | Ficha local del negocio actual. **Solo ADMIN** (si no, 403). Una ficha de otro negocio no devuelve nada: el filtro va siempre con `negocioId` y con RLS. Se usa en el historial de Clientes (§3). |

- **Implementación:** se añade a `ReservaFiltros.criterio` (o a una sobrecarga) y a `ReservaConsultaService.listar`. El orden actual (`inicio`, `id`) no cambia.
  - Las condiciones de búsqueda usan `join` y no `fetch`, para no romper el `count`.
- **Pantalla** `features/citas/citas.ts`:
  - **Filtros, en una sola fila en escritorio y plegables en el celular:**
    - búsqueda, con 300 ms de espera y mínimo 2 caracteres;
    - rango de fechas: hoy, próximos 7 días, este mes o un rango propio con `mat-date-range-input`. Por defecto, de hoy a 30 días;
    - barbero (lista de `BarberosApi`), con «Todos»;
    - estado, con «Todos» y las etiquetas de `estado-reserva-chip`.
  - **Resultados:**
    - escritorio: tabla con fecha y hora en Lima, cliente, servicio, barbero, estado y precio;
    - celular: tarjetas (`lista-adaptable`);
    - paginación con `paginador-es`, de 20 en 20;
    - el estado vacío distingue «sin citas en el rango» de «sin resultados para la búsqueda».
  - **Detalle:** al elegir una fila se abre el mismo panel de detalle que la Agenda, como panel lateral en escritorio y hoja inferior a pantalla completa en el celular.
    - Muestra los datos y `app-agenda-acciones` con los mismos diálogos (transición, cancelar, reprogramar y auditoría).
    - Tras una acción se recarga la página actual.
    - **Ninguna regla en el frontend:** las acciones salen de `reserva.permisos`.
  - La URL conserva los filtros (`queryParams`), para poder volver con el botón Atrás.
- **Navegación:** «Citas» en el lateral, en el grupo *Día a día* (Inicio, Agenda, Citas, Clientes). En la barra inferior del celular sigue en «Más», para no pasar de 4 elementos.
- **Pruebas:**
  - servidor (`ReservaAgendaIT` o una clase nueva `ReservaBusquedaIT`):
    - `q` por nombre, teléfono y código;
    - escape de `%` y `_`;
    - `q` corto da 400;
    - barbero con `q` da 403;
    - `fichaId` de otro negocio no devuelve nada;
    - combinación con `estado` y `barberoId`;
  - unitarias: filtros a `queryParams`, carga, paginación, vacío y error, y apertura del detalle;
  - E2E: buscar un cliente de la demostración, abrir el detalle y confirmar (o cancelar) desde la lista.

## 3. Lista de Clientes (`/n/{slug}/clientes`, PROPIETARIO o ENCARGADO)
**Servidor (V2-DA-136), en `customers`:**
- **`GET /api/clientes?q=&activos=&pagina=&tamano=`**
  - Permiso: `exigirGestion` (si no, 403).
  - Filtra siempre por el negocio actual, además de RLS.
  - `q` (2 a 60 caracteres, con escape) busca en el nombre y el teléfono de la ficha.
  - `activos`: `true` por defecto; `false` devuelve todas.
  - Las fichas anonimizadas no aparecen.
  - Orden: nombre y después id.
  - Respuesta: `PaginaDto<ClienteResumenDto>` con los campos `id`, `nombre`, `telefono`, `activo`, `tieneCuenta` (booleano, sin correo), `citas` (total), `completadas`, `inasistencias` (`NO_ASISTIO`), `canceladas`, `ultimaVisita` (inicio de la última `COMPLETADA`, ISO o null) y `proximaCita` (inicio de la próxima `PENDIENTE` o `CONFIRMADA` futura según el `Clock`, ISO o null).
  - Los recuentos salen de **una sola consulta agregada** por página (`GROUP BY` sobre los ids de la página), sin N+1.
- **`GET /api/clientes/{id}`:** ya existe; devuelve la ficha. **`PATCH /api/clientes/{id}`:** ya existe; edita el nombre y el teléfono locales.
- **Historial:** `GET /api/reservas?fichaId={id}&desde=…&hasta=…` (§2). Por defecto, el último año: de hoy − 365 días a hoy.
  - **Pendiente:** el rango máximo es de 366 días, así que lo anterior no se ve. Se anota como limitación.
- **Pantalla `features/clientes/clientes.ts`** (lista) y `cliente-ficha.ts` (detalle, ruta `/n/{slug}/clientes/:id`):
  - **Lista:** búsqueda, alternador «Solo activos / Todos» y tabla en escritorio o tarjetas en el celular, con el nombre, el teléfono, las citas, la última visita y la próxima cita.
  - **Ficha:**
    - datos (nombre y teléfono) con «Editar» (diálogo con el PATCH existente);
    - cifras (citas, completadas, inasistencias y canceladas);
    - «Nueva cita para este cliente» (la reserva asistida que ya existe: `/n/{slug}/reservar` con el cliente preseleccionado si la reserva asistida lo admite; si no, se enlaza sin preselección y se anota);
    - el historial con la misma tabla de Citas, filtrada por `fichaId`.
  - El teléfono es un enlace `tel:` de 44 px.
  - **Ficha ajena o inexistente:** 404 → estado «Cliente no encontrado» con «Volver a Clientes».
- **Sin notas internas:** el doc 24 las proponía, pero exigen DDL nuevo; se dejan como *Could* (pendiente).
- **Pruebas:**
  - servidor `ClienteListaIT`:
    - permisos (barbero y cliente 403);
    - separación (las fichas de B no aparecen en A, también con el mismo usuario en las dos barberías);
    - búsqueda y escape;
    - recuentos correctos con reservas en estados mezclados;
    - `proximaCita` con un `Clock` fijo;
    - las fichas anonimizadas no aparecen;
    - paginación;
  - unitarias de la lista y la ficha;
  - E2E: lista, ficha y edición del teléfono, y que la ficha de un cliente de la segunda barbería da 404 (en `v2-acc-segunda-barberia` o en una prueba nueva).

## 4. Recuperación de acceso por correo
**Hoy:** solo existe la contraseña temporal que entrega la barbería (CP-17) y que, según V2-RN-16, no sirve si la cuenta está en varias barberías. No hay correo saliente (P2-04).

**Recorrido:**
1. En `/ingresar`, el enlace «¿Olvidó su contraseña?» lleva a `/recuperar` y pasa el correo si ya estaba escrito.
2. `/recuperar`: campo de correo → `POST /api/auth/recuperacion {correo}`.
   - **Siempre 202**, con el mismo cuerpo vacío. Un formato de correo no válido sí da 400 `VALIDACION`: no revela nada.
   - La pantalla muestra, ocurra lo que ocurra: «Si ese correo tiene una cuenta, le enviamos un enlace para crear una contraseña nueva. Revise también el correo no deseado. El enlace vence en 30 minutos.».
3. El correo contiene el enlace `{urlPublica}/restablecer#{token}`.
   - El token va en el **fragmento**, para que no llegue a los registros del servidor ni a `Referer`.
4. `/restablecer`:
   - lee el fragmento y lo **borra de la barra de direcciones** (`history.replaceState`);
   - valida el token con `POST /api/auth/recuperacion/validar {token}` → 204, o 400 `ENLACE_NO_VALIDO`;
   - si es válido, muestra «Nueva contraseña» y «Repetir contraseña» con las mismas reglas visibles que «Cambiar contraseña»;
   - el envío va a `POST /api/auth/recuperacion/confirmar {token, password}` → 204. El error de política es el mismo código que el cambio de contraseña actual, y el de enlace, 400 `ENLACE_NO_VALIDO`.
5. **Resultado:**
   - Éxito: «Su contraseña se cambió. Ingrese con la nueva.», con un botón «Ingresar» a `/ingresar` y el correo sin rellenar. No se inicia sesión automáticamente.
   - Enlace vencido o usado: «Este enlace ya no sirve. Pida uno nuevo.», con un botón a `/recuperar`.

**Servidor (V2-DA-134), en `auth/recuperacion/`:**
- **Migración `V120__recuperacion_acceso.sql`:**
  - tabla `recuperacion_acceso` con las columnas:
    - `id bigint generated always as identity`;
    - `usuario_id bigint not null` con FK a `usuario`, `on delete cascade`;
    - `token_hash char(64) not null`, con la restricción `recuperacion_acceso_token_unico` (SHA-256 en hexadecimal; **nunca el token**);
    - `creado_en timestamptz not null`;
    - `expira_en timestamptz not null`;
    - `usado_en timestamptz null`;
  - restricción `recuperacion_acceso_expira_tras_creacion` (`expira_en > creado_en`);
  - índice `(usuario_id, creado_en)`;
  - `GRANT SELECT, INSERT, UPDATE, DELETE` al rol de la aplicación, como en V119;
  - es una tabla global, como `usuario`: sin `negocio_id` ni RLS.
- **`solicitar(correo)`, transaccional:** normaliza el correo (RN-24) y busca la cuenta.
  - Si no existe, está inactiva o anonimizada, no hace nada.
  - Si tiene **3 o más solicitudes en la última hora** (contadas por `creado_en`), no hace nada (límite silencioso).
  - En los demás casos:
    - invalida los tokens pendientes de la cuenta, poniendo `usado_en = ahora`;
    - genera 32 bytes con `SecureRandom` en Base64URL sin relleno (43 caracteres);
    - guarda su SHA-256 con `expira_en = ahora + 30 min`, siempre con el `Clock`;
    - publica el envío del correo **después del commit** (`@TransactionalEventListener(AFTER_COMMIT)`) en un ejecutor propio, para que el tiempo de respuesta no dependa de si la cuenta existe ni de la latencia del correo.
- **`validar(token)`:** busca por hash. Es válido si existe, `usado_en` es null, `expira_en > ahora` y la cuenta está activa. Si no, `ENLACE_NO_VALIDO`. No modifica nada.
- **`confirmar(token, password)`, transaccional:**
  - lee el token con **bloqueo pesimista** (`PESSIMISTIC_WRITE`) para que dos envíos simultáneos no lo usen dos veces, y vuelve a validarlo;
  - aplica `PoliticaPassword` y BCrypt;
  - `usuario.cambiarPassword(hash, false, ahora)`, que incrementa `token_version` y **revoca todas las sesiones**;
  - limpia el bloqueo por intentos fallidos (RN-25);
  - marca el token como usado e invalida los demás pendientes de la cuenta.
  - Si la cuenta solo tenía Google (`password_hash` nulo), queda con contraseña además de Google.
- **Correo:**
  - interfaz `EnvioCorreo` con la operación `enviar(destinatario, asunto, texto)`, solo con texto y sin HTML ni seguimiento.
  - **`CorreoSmtp`:** se activa si `spring.mail.host` está definido (`BT_MAIL_HOST`, `BT_MAIL_PORT`, `BT_MAIL_USER`, `BT_MAIL_PASSWORD` y `BT_MAIL_REMITENTE`). Usa `spring-boot-starter-mail`, con la versión de Spring Boot.
  - **`CorreoBuzonLocal`:** se activa si `barberturno.correo.buzon-local` (`BT_CORREO_BUZON`) apunta a un directorio y no hay SMTP. Escribe cada mensaje en un archivo `.txt` de ese directorio. Es **solo para desarrollo y E2E**: con el perfil `prod`, la aplicación no arranca si está definido.
  - **`CorreoNoConfigurado`:** se usa si no hay ninguno de los dos. Registra un aviso **sin el correo ni el token** («recuperación solicitada, pero no hay correo configurado») y no envía nada.
  - **`barberturno.correo.url-publica` (`BT_URL_PUBLICA`):** base de los enlaces. Es obligatoria si hay SMTP. **Nunca se deduce de la cabecera `Host`**, porque permitiría envenenar los enlaces. En `dev` vale `http://localhost:8081`.
- **Seguridad:**
  - los tres POST son públicos (`permitAll`) y llevan CSRF, como `/api/auth/login`;
  - `PasswordTemporalFilter` ya deja pasar `/api/auth/**`;
  - las respuestas llevan `Cache-Control: no-store`;
  - nunca se registran el token, el hash ni el correo completo.
- **Nuevo `ErrorCodigo.ENLACE_NO_VALIDO(400, "Enlace no válido")`.**
- **Pruebas:**
  - servidor `RecuperacionAccesoIT`:
    - 202 para un correo existente, inexistente e inactivo, con el mismo cuerpo;
    - se escribe un mensaje en el buzón solo para la cuenta activa;
    - el token guardado es el hash, distinto del enviado;
    - validar y confirmar;
    - la sesión anterior queda revocada (`token_version`);
    - un segundo uso da `ENLACE_NO_VALIDO`;
    - vencimiento a los 31 minutos con `RelojAjustable`;
    - el límite de 3 por hora;
    - una solicitud nueva invalida la anterior;
    - política de contraseña;
    - una cuenta solo con Google queda con contraseña;
    - el desbloqueo RN-25;
  - unitarias de `EnvioCorreo` (selección por propiedades) y del arranque `prod` con buzón (falla);
  - frontend: unitarias de `recuperar` y `restablecer` (fragmento borrado, mensajes, errores) y del enlace en `ingresar`;
  - E2E: pedir el enlace, leer el `.txt` del buzón, restablecer, ingresar con la nueva contraseña y comprobar que el enlace ya no sirve.
- **Dependencia externa (pendiente D-FN-2):** para enviar correos reales hace falta un servidor SMTP con remitente verificado y las variables `BT_MAIL_*` y `BT_URL_PUBLICA` en Azure. Por ejemplo, Azure Communication Services Email o un SMTP del dominio. Sin eso, en producción la solicitud responde igual, pero no llega ningún correo. **La decisión del proveedor y su coste corresponde al responsable.**

## 5. Navegación y rutas (las integra el coordinador)
- **`negocio.routes.ts`:**
  - `citas` con `rolGuard(['ADMIN'])`;
  - `clientes` y `clientes/:id` con `gestionGuard(['PROPIETARIO', 'ENCARGADO'])`.
- **`shell.routes.ts`:** `recuperar` y `restablecer` son públicas. `''` sin sesión carga `InicioPublico`.
- **`layout/shell`:** el grupo *Día a día* pasa a ser Inicio, Agenda, Citas y Clientes.
- **E2E de recorrido de pantallas** (`v2-ui-rediseno.spec.ts`): añade el inicio público, recuperar, el enlace enviado, restablecer (válido y vencido), Citas (con filtros y el detalle abierto), Clientes y la ficha.

## 6. Decisiones
| ID | Fecha | Decisión | Motivo |
|---|---|---|---|
| V2-DA-134 | 29/11/2026 | Recuperación por correo con un token aleatorio de 256 bits, guardado como SHA-256, de un solo uso y con 30 minutos de vigencia. El token viaja en el fragmento del enlace. La respuesta es 202 siempre y el correo se envía después del commit. Hay tres implementaciones de `EnvioCorreo` (SMTP, buzón local en desarrollo y no configurado). | Cubre P6 sin depender de la barbería, no revela qué correos están registrados y se puede probar sin un proveedor. |
| V2-DA-135 | 29/11/2026 | `GET /api/reservas` acepta además `q` y `fichaId`, ambos solo para ADMIN. | La lista de Citas y el historial de Clientes reutilizan la consulta de la Agenda, sin crear un endpoint paralelo. |
| V2-DA-136 | 29/11/2026 | `GET /api/clientes` devuelve una lista paginada con los recuentos de una sola consulta agregada. Sin notas internas. | La ficha con su historial es útil sin DDL nuevo. Las notas quedan como *Could*. |
| V2-DA-137 | 29/11/2026 | `/` sin sesión muestra el inicio público, sin directorio de barberías. Un visitante que nunca tuvo identidad conserva en su dispositivo el nombre corto público de su última barbería al limpiarse el estado por el 401 de arranque (amplía V2-DA-122, que solo conservaba el borrador); al cerrar una sesión se sigue olvidando. | Da una portada que no es solo un login (requisito de la marca de Google, 23 [G6]) sin exponer la lista de negocios. |
| V2-DA-138 | 29/11/2026 | La búsqueda por texto exige de 2 a 60 caracteres y escapa los comodines. | Evita consultas costosas y comodines inyectados. |

## 7. Pendientes del responsable
- **D-FN-1:** si se quiere un directorio público de barberías (qué datos se muestran y si cada barbería puede excluirse).
- **D-FN-2:** el proveedor de correo y su coste, el remitente y el dominio, y las variables `BT_MAIL_*` y `BT_URL_PUBLICA` en Azure.
