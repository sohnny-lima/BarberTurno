# V2-FN · Inicio público, Citas, Clientes y recuperación de acceso — evidencias

- **Encargo del responsable (29/11/2026):** completar las cuatro funciones con el sistema A, revisión cruzada (Gemini ↔ Copilot, y ambos sobre Claude), investigar la prueba intermitente 04 y el solapamiento del panel de la Agenda, y entregar una versión local navegable.
- **Diseño:** [`../../28-funciones-inicio-citas-clientes-recuperacion.md`](../../28-funciones-inicio-citas-clientes-recuperacion.md) (V2-DA-134…138).
- **Rama de integración:** `tarea/V2-FN-funciones` (worktree `D:\Proyectos\BarberTurno-fn`), sobre el rediseño `tarea/V2-UI-E6-rediseno` (`d0ee062`).
- **Límites:** sin push, sin merge a `main`, sin despliegue en Azure.

## 1. Quién hizo qué

| Bloque | Implementó | Revisó | Resultado de la revisión |
|---|---|---|---|
| Recuperación de acceso (servidor, V120, correo, pantallas) | Copilot c015, c015b, c015c; Claude (mapeo `char(64)`, prueba fuera de transacción, colas separadas) | Codex 173 y 174, Gemini g162b | Doble uso del token bajo concurrencia (alta) y enumeración por bloqueo en la solicitud (media), ambos corregidos con pruebas concurrentes reales; cola compartida (media), corregida |
| Lista de Citas (`q` y `fichaId` en `GET /api/reservas`, pantalla) | Copilot c016, c016b | Gemini g163b | Aprobado |
| Lista y ficha de Clientes (`GET /api/clientes`, pantalla) | Gemini g160 | Copilot c017 | Sin defectos de código; la regla de seguridad que faltaba la halló el E2E (véase §3) |
| Inicio público | Gemini g161 | Copilot c017 | Sin defectos de código; el envío nativo del formulario lo halló el E2E |
| Agenda (solapamiento), prueba 04, navegación, rutas, integración | Claude | Gemini g163b, Copilot c017 y c019 | c019: papel degradado sin revalidar → corregido (recarga si cambia el papel tras un 403) |
| Revisión visual con capturas reales | — | Gemini g164 y Copilot c018 | Véase §4 |

## 2. Pruebas (código final)

| Prueba | Resultado |
|---|---|
| Unitarias del frontend (`ng test`) | **797 de 797** |
| `npm run lint` (ESLint, tipos de los E2E, comprobación de estilos) y build | OK; sin valores visuales escritos a mano |
| E2E de regresión + funciones nuevas (`recorrido`, `v2-11-bandeja`, `v2-acc-segunda-barberia`, `v2-fn-citas`, `v2-fn-clientes`, `v2-fn-inicio`, `v2-fn-recuperacion`; Chromium y Firefox, 1440 y 360 px) | **116 de 116** en el código final (Chromium 58/58 en la pasada final; Firefox 58/58 tras corregir la carrera de la prueba 20, véase §4) |
| E2E de la PWA | **30 de 30** |
| Recorrido de pantallas (`v2-ui-rediseno.spec.ts`) | **18 de 18**: 77 pantallas o estados (75 en 390 y 360 px, 74 en 1440 px), **0 desbordes, 0 infracciones graves o críticas de axe**. Detalle en [`inventario.md`](inventario.md) |
| Servidor: IT de las funciones (`RecuperacionAccesoIT` 10, `ClienteListaIT` 7, `ReservaBusquedaIT` 5) y afectadas (`AuthIT`, `SecurityConfigIT`, `EsquemaIT`, `ReservaConsultaIT`, `ReporteIT`, `FichaClienteIT`, `SegundaBarberiaIT`…) | En verde |
| `./mvnw verify` completo (Javadoc estricto) | **4233 pruebas, 0 fallos**; la primera ejecución falló solo por 4 avisos de Javadoc en la recuperación, corregidos (`bb1ed0b`); `verify` posterior sin avisos |

## 3. Defectos hallados al probar la aplicación funcionando (y corregidos)
1. `GET /api/clientes` caía en `denyAll` (403): la IT llamaba al controlador sin pasar por la seguridad. Regla añadida y prueba HTTP 200.
2. El formulario del inicio público no tenía `formGroup`: el navegador lo enviaba y recargaba `/`.
3. El visitante perdía su última barbería en cada carga (el 401 de arranque limpiaba `barberturno.*`): el «Volver a…» nunca aparecía. V2-DA-137 amplía V2-DA-122.
4. Cada cambio de filtros recreaba la página (`runGuardsAndResolvers: 'always'` ponía la barbería en «cargando»): se perdían el foco y los filtros abiertos en el celular y se repetían peticiones. Ahora solo se revalida al cambiar de sección, de barbería o de papel, o al recargar.
5. Panel de detalle: a 800 px la hoja inferior quedaba bajo el lateral fijo; a 1024 px la cuadrícula quedaba demasiado estrecha; a 1440 px con el panel abierto se cortaban las etiquetas de los filtros de Citas. Ahora panel lateral desde 1200 px y hoja inferior tras el lateral de 768 a 1199 px.
6. Tarjetas de Citas en el celular sin `role="listitem"` (axe).

## 4. Prueba intermitente 04 y solapamiento del panel
- **Prueba 04:** reproducida en 2 de 150 medidas aisladas (formulario de bloqueos con 30–65 px de ancho). Causa: tras redimensionar, el lateral cambia de fijo a desplegable con `BreakpointObserver` (asíncrono) y el contenido conserva un instante el hueco del lateral. Es un estado transitorio de un fotograma, no un defecto visible. La prueba espera ahora a que el armazón se asiente (`esperarArmazon`): 0 de 150.
- **Solapamiento:** confirmado entre 768 y 1199 px (el panel de 384 px tapaba columnas). Corregido como se indica en §3.5; la prueba 12 comprueba a 767, 768, 1023, 1024, 1199 y 1200 px que el panel no tapa ninguna columna y que la hoja empieza tras el lateral.
- **Prueba 20 (Firefox, intermitente ya antes):** el diálogo «Nueva barbería» enfoca el primer campo al terminar su animación; si la prueba ya escribía la dirección web, el foco tardío llevaba ese texto al «Nombre» y el botón no enviaba nada. La prueba espera ahora el foco inicial (6 de 6 aislada; Firefox completo 58/58).
- **Revisión visual:** véase §6.

## 5. Pendientes externos y límites
- **Correo real (D-FN-2):** sin un SMTP con remitente verificado y las variables `BT_MAIL_HOST`, `BT_MAIL_PORT`, `BT_MAIL_USER`, `BT_MAIL_PASSWORD`, `BT_MAIL_REMITENTE` y `BT_URL_PUBLICA` en Azure, la recuperación responde igual pero **no llega ningún correo** (se registra un aviso sin datos). Comprobado solo con el buzón local.
- **Directorio público de barberías (D-FN-1):** no existe; el inicio público busca por enlace o nombre corto.
- **Google real** y **APK en un teléfono:** no comprobados (siguen pendientes del rediseño).
- **Historial de Clientes:** muestra el último año (la consulta admite 366 días como máximo).
- **E2E con reloj fijo:** `page.clock.setFixedTime` congela `debounceTime`; la búsqueda automática a los 300 ms la cubren las unitarias y los E2E buscan con Intro.

## 6. Revisión visual independiente (capturas reales)
Reparto: **Gemini g164** revisó las pantallas de Copilot (Citas, recuperación) y parte de las de Claude (Agenda, panel y administración), 108 capturas; **Copilot c018, c018b y c018c** revisó las de Gemini (Clientes, inicio público) y el resto de las de Claude (visitante, cliente, barbero, multirol), 116 capturas en tres lotes (el visor de Copilot admite 50 imágenes por sesión).

| Hallazgo | Revisor | Decisión |
|---|---|---|
| Filtros de Citas con etiquetas cortadas a 1440 px | g164 | Corregido (Copilot c016c: dos filas) |
| «Cliente no encontrado» sin el patrón de estado vacío y con el título cortado en la cabecera | c018, c018b | Corregido (Gemini g165) |
| Tira de la semana con el domingo cortado a 360 px | c018, g164 | Corregido (Claude) |
| Panel de la Agenda «al final de la página» a 800 y 1024 px | g164 | Artefacto de la captura ampliada al alto del contenido; la hoja es fija. Comprobado a tamaño de ventana y las capturas de los paneles se toman ahora así |
| Doble borde en los campos con foco | g164 | **Se mantiene:** el anillo de 3 px del propio control es la decisión de accesibilidad de g156b y lo comprueban los E2E y la PWA (`evidencia-v2`, `recorrido`). Cambiarlo exige rehacer esa verificación; queda como preferencia |
| Diálogos de barbero y reprogramar con contenido cortado a 360 px | g164 | No es un defecto: contenido desplazable con las acciones fijas (Material) |
| Títulos largos cortados con «…» en la barra superior del celular | g164 | Preferencia; se mantiene la elipsis (el título completo está en la página) |
| Barra inferior de 2 o 3 destinos para cliente y barbero | c018 | Por diseño: solo el panel del dueño tiene 4 + «Más» |

c018c (escritorio) y g163b: **aprobados**.

## 7. Versión local navegable
Script `D:\Proyectos\BarberTurno-fn\.local\navegar-v2-fn.ps1` (fuera de Git, como el resto de `.local/`):
- Desde PowerShell: `& 'D:\Proyectos\BarberTurno-fn\.local\navegar-v2-fn.ps1'`. Pide una clave para las cuentas ficticias (no se muestra ni se guarda), arranca la aplicación con los datos de demostración sobre la base desechable `barberturno_v2_test` y abre `http://localhost:8081/`. Ctrl+C la detiene y vacía la base.
- Cuentas: `cliente@ejemplo.test` (cliente), `encargado@ejemplo.test` (panel: Citas, Clientes, Agenda), `multirol@ejemplo.test` (propietario y cliente), `carlos@ejemplo.test` (barbero), `plataforma@ejemplo.test` (plataforma).
- El reloj se fija al 28/09/2026 09:00 de Lima para que la agenda de la demostración tenga citas (`-FechaReal` usa la fecha de hoy).
- Los correos de recuperación se escriben como `.txt` en la carpeta `.local\correos` de ese worktree: abra el archivo y pegue el enlace en el navegador.
- Comprobación automática `-Verificar` (29/11/2026): «portada 200, recuperación 202, correos nuevos en el buzón: 1».
- No puede ejecutarse a la vez que las pruebas (comparten la base desechable).

## 8. Capturas
- Galería local: [`galeria.html`](galeria.html) (pestañas 390, 360 y 1440 px; las funciones nuevas primero).
- Inventario por pantalla: [`inventario.md`](inventario.md). Capturas en `capturas/{celular,estrecho,escritorio}`.
