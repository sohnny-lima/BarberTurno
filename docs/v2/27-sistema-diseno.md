# BarberTurno v2 · 27 · Sistema de diseño A (Zinc + Figtree) y rediseño completo

> **Decisión D-UI-1 (responsable, 28/11/2026):** propuesta A completa: grises Zinc, Figtree, títulos rectos, botones en píldora y tarjetas sin sombra. Se aplica a **todas** las pantallas existentes. Caja y Comisiones quedan fuera (no existen).
> **Límites:** solo presentación y navegación. Sin cambios de servidor, contratos de API, reglas de negocio ni permisos (freeze, AGENTS.md §5). Sin push, merge a `main` ni Azure.
> **Rama de integración:** `tarea/V2-UI-E6-rediseno` (worktree `D:\Proyectos\BarberTurno-rd`), desde E1b `5453e4a` + E5 `52a1ca3`.
> Comparación y razones: [26-propuesta-sistema-diseno.md](26-propuesta-sistema-diseno.md). Contraste: [pruebas/v2-ui-sistemas/contraste.md](pruebas/v2-ui-sistemas/contraste.md).

## 1. Fuente única
| Archivo | Contenido | Responsable |
|---|---|---|
| `frontend/src/tailwind.css` | **Todos** los valores: primitivas `--color-bt-*` (Zinc), roles de color, estados, avisos, gráficos, tipografía (`--texto-*`, `--alto-*`, `--peso-*`, atajos `--fuente-*`), espacios, radios, sombras, iconos y alturas de control | Claude |
| `frontend/src/styles.scss` | Tema y *overrides* de Angular Material apuntando a los roles; elementos base (`h1`–`h3`, enlaces, foco); clases globales (`.tarjeta`, `.aviso-*`, `.mensaje`, `.etiqueta`, `.cifra`, `.titulo-display`, `.tique*`); escala adaptable | Claude |
| `frontend/src/theme-colors.scss` | Paleta tonal M3 con el matiz Zinc (casi no se usa: los roles mandan) | Claude |
| `frontend/tools/comprobar-estilos.mjs` (`npm run lint:estilos`) | Rechaza en `src/app` colores, `font-size`, `font` con px, `font-weight` numérico, `border-radius` y `box-shadow` escritos a mano, y tokens de espacio usados como grosor de borde o contorno | Claude |

Regla: **un componente nunca escribe un valor visual**; usa un rol. Si falta un rol, se pide al coordinador (no se inventa en el componente).

## 2. Color (roles)
| Rol | Valor | Uso |
|---|---|---|
| `--color-fondo` | 50 `#fafafa` | Fondo de la aplicación |
| `--color-superficie` | blanco | Tarjetas, paneles, diálogos, barra lateral |
| `--color-superficie-2` | 100 `#f4f4f5` | Relleno suave: filas seleccionadas, chips neutros, cabeceras de tabla, zonas de solo lectura |
| `--color-linea` / `--color-linea-fuerte` | 200 / 300 | Separadores y bordes de tarjeta (decorativos) |
| `--color-borde-control` | 450 `#888792` (3,5:1) | Borde de campos, casillas y botones contorneados |
| `--color-tinta` / `--color-texto-2` / `--color-texto-3` | 950 / 600 / 500 | Texto principal / secundario (7,7:1) / terciario o marcador (4,8:1) |
| `--color-texto-desactivado` | 400 | Solo decorativo o desactivado (exento) |
| `--color-principal` (+`-hover`, `-activo`) | 900 → 800 → 700 | Botón principal, píldora activa del menú, selección fuerte |
| `--color-sobre-principal` (+`-2`) | 50 (300) | Texto sobre el principal (secundario sobre el principal) |
| `--color-secundario` (+`-hover`, `-activo`) | 100 → 200 → 300 | Botón tonal, *hover* de contorneados y filas |
| `--color-fondo-desactivado` | 100 | Fondo de controles desactivados (texto `--color-texto-3`) |
| `--color-foco` | 950 | Contorno de foco: 3 px, desfase 2 px, anillo blanco |
| `--color-seleccion-borde` / `-fondo` | 950 / 100 | Opción elegida: borde 2 px + fondo + ✓ |
| `--color-velo` | 950 al 48 % | Fondo de diálogos y cajones |

**Estados de cita** (texto / fondo; siempre con texto y señal no cromática): pendiente `--color-pendiente[-fondo]` ◷, confirmada ✓, en atención ●, completada ✔, cancelada ✕ (tachado), no asistió !.
**Avisos** (texto / fondo / borde): `--color-error-*`, `--color-aviso-*` (advertencia), `--color-exito-*`, `--color-info-*`; error de campo `--color-error-campo`; riesgo (cancelar, no asistió) `--color-riesgo` y `--color-riesgo-borde`. Clases listas: `.aviso.aviso-error|advertencia|exito|info`.
**Gráficos:** `--color-grafico-1…5` en ese orden fijo (azul, naranja, verde azulado, violeta, magenta), validados para daltonismo; el texto de los gráficos usa los roles de texto, nunca el color de la serie. Leyenda siempre con ≥ 2 series.

## 3. Tipografía (Figtree variable, títulos rectos, cifras tabulares)
| Rol | Tamaño / interlineado | Peso | Atajo |
|---|---|---|---|
| Display (portadas, cifra principal de una página) | 32/38 celular · 40/46 escritorio | 800 | `.titulo-display`, `--fuente-display` |
| Título de página (`h1`) | 24/30 celular · 28/34 escritorio | 800, −0,01em | `--fuente-titulo` |
| Subtítulo (`h2`) | 20/28 | 700 | `--fuente-subtitulo` |
| Sección / título de tarjeta (`h3`) | 17/24 | 700 | `--fuente-seccion` |
| Cuerpo | 16/24 | 400 (fuerte 600) | `--fuente-cuerpo`, `--fuente-cuerpo-fuerte` |
| Botón | 15/20 | 650 | `--fuente-boton` (Material ya lo aplica) |
| Pequeño (metadatos, ayudas) | 14/20 | 400 (fuerte 600) | `--fuente-pequeno`, `--fuente-pequeno-fuerte` |
| Etiqueta (cabeceras de tabla, rótulos de campo, chips) | 13/16 | 600 | `--fuente-etiqueta`, `.etiqueta` |
| Mini (barra inferior, sobrerrótulos en mayúsculas) | 12/16 | 600 | `--fuente-mini` |
| Cifra / cifra grande / cifra principal | 14/20 · 36/40 (32/36 celular) · 44/48 (48/52 escritorio) | 750 / 750 / 800 | `--fuente-cifra*` + `font-variant-numeric: tabular-nums` (`.cifra`) |

Horas, importes, códigos BT y conteos: siempre `tabular-nums`. Mayúsculas solo en sobrerrótulos `--fuente-mini` con `letter-spacing: 0.04em`.

## 4. Espacio, forma, sombra, iconos
- **Espacios:** `--espacio-1…16` (4, 8, 12, 16, 20, 24, 32, 40, 48, 64). Página: 16 px de margen en el celular, 32–40 px en escritorio; separación entre tarjetas 16–20 px.
- **Radios:** `--radius-marca` 4 (barras de gráfico), `--radius-pequeno` 8 (chips cuadrados, miniaturas), `--radius-control` 12 (campos, botón de texto, menús), `--radius-dia` 14 (días y franjas), `--radius-tarjeta` 16, `--radius-panel`/`--radius-dialogo` 20, `--radius-pildora` (botones, chips de estado, filtros, píldora del menú).
- **Sombras:** tarjetas **sin sombra** (borde `--color-linea`). `--sombra-flotante` solo en elementos que flotan (barra fija de la reserva, panel lateral superpuesto, menús); `--sombra-dialogo` en diálogos.
- **Iconos:** SVG en línea, `viewBox="0 0 24 24"`, `fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round"`, tamaño `--icono-tamano` (20) o `--icono-tamano-grande` (24); el trazo lo fija la regla global (`--icono-trazo` 1,75). Iconos decorativos con `aria-hidden="true"`; los botones solo con icono llevan `aria-label`. Nada de `mat-icon` ni fuentes de iconos.
- **Controles:** objetivo táctil ≥ `--alto-control` (44); acción principal `--alto-accion` (48).

## 5. Patrones de componentes
- **Botones (jerarquía):** una acción principal por vista (`mat-flat-button`, píldora negra); secundarias `mat-stroked-button` (píldora contorneada) o tonal; terciarias `mat-button`; riesgo con la clase `.riesgo` (texto o contorno rojo; en la confirmación de una acción destructiva, `mat-flat-button class="riesgo"`: relleno rojo). Hover/activo/foco/desactivado los aplica `styles.scss`.
- **Cabecera de página:** `h1` + línea de contexto `--fuente-pequeno` en `--color-texto-2` + acciones a la derecha (en el celular, debajo y a todo el ancho).
- **Tarjeta:** `.tarjeta` o `background: --color-superficie; border: 1px solid --color-linea; border-radius: --radius-tarjeta;` relleno 20–24 (16 en el celular). Título `h3` o `--fuente-seccion`.
- **Listas y tablas:** filas de ≥ 56 px separadas por `--color-linea`; cabecera `--fuente-etiqueta` en `--color-texto-2` sobre `--color-superficie-2`; *hover* `--color-superficie-2`; cifras alineadas a la derecha con `tabular-nums`. En el celular, la tabla pasa a tarjetas-fila (patrón `lista-adaptable`).
- **Filtros:** píldoras (`mat-button-toggle` o botones `--radius-pildora`) con conteo `tabular-nums`; la activa en `--color-principal`.
- **Formularios:** `mat-form-field appearance="outline"`, rótulo siempre visible, ayuda en `--fuente-pequeno`, error en `--color-error-campo` descrito por `aria-describedby`; secciones con `h3`; acciones al final (principal a la derecha en escritorio, a todo el ancho en el celular).
- **Diálogos:** título `--fuente-subtitulo`, texto `--color-texto-2`, acciones a la derecha: cancelar (texto) + principal o de riesgo. Ancho 480/540/760 px; en el celular, casi a pantalla completa.
- **Chips de estado:** `--radius-pildora`, `--fuente-etiqueta`, colores del estado, icono/carácter + texto.
- **Indicadores (KPI):** tarjeta con rótulo `--fuente-etiqueta` (`--color-texto-2`) y cifra `--fuente-cifra-grande`.
- **Estados vacío, de carga y de error:** vacío = icono 24 en `--color-texto-3` + frase + acción; carga = esqueleto con `--color-superficie-2` (respeta `prefers-reduced-motion`); error = `.aviso.aviso-error` + botón «Reintentar».
- **Avisos transitorios:** *snackbar* oscuro (ya configurado).

## 6. Adaptación (celular, tableta, escritorio, PWA)
- Cortes: celular ≤ 767 px; tableta 768–1199; escritorio ≥ 1200 (el que ya usa la Agenda).
- Sin desbordes horizontales a 360 px de ancho (salvo una cuadrícula con desplazamiento propio y visible, como la Agenda).
- Barras fijas con `env(safe-area-inset-*)` (variables `--borde-*` ya definidas).
- PWA y TWA: `theme_color` `#09090B`, fondo `#FAFAFA`, iconos regenerados (`frontend/tools/generar-iconos.mjs`) y `android/twa-manifest.json` con los mismos colores.

## 7. Agenda: rediseño completo (bloque C)
Objetivo: pasar de una tabla a una **agenda visual**, sin cambios de servidor. Datos: `GET /reservas` (como hoy), `BarberosApi.listar(true)` (ADMIN), `HorariosApi.jornadas(id)` y `HorariosApi.bloqueos(id, desde, hasta)` (ADMIN o el BARBERO asignado; un 404 o error de jornadas o bloqueos no impide ver las citas: se muestran sin sombreado y con un aviso discreto).
1. **Barra de herramientas:** `h1` «Agenda» + fecha larga del periodo; segmento Día/Semana; ‹ Hoy ›; campo «Fecha de Lima» (se conserva); filtro «Barbero» (ADMIN); botón de icono «Actualizar agenda»; resumen de estados en píldoras con conteo (solo informativo).
2. **Día, escritorio y tableta (≥ 768):** cuadrícula de tiempo con una **columna por barbero** (ADMIN con «Todos»: los barberos activos y los que tengan citas ese día; con filtro o BARBERO: una columna). Cabecera de columna: iniciales, nombre y número de citas. Eje de horas a la izquierda (cada 30 min, `tabular-nums`) desde la primera jornada o cita (por defecto 08:00) hasta la última (por defecto 20:00). Altura fija por minuto (p. ej. 1,6 px). Fuera de la jornada: fondo `--color-superficie-2`; **bloqueos**: franja rayada con el motivo. **Línea «Ahora»** (solo hoy), con la hora. Si no caben las columnas, desplazamiento horizontal dentro de la cuadrícula (eje de horas fijo).
3. **Bloque de cita:** botón posicionado por hora y duración con borde izquierdo de 4 px del color del estado, fondo del estado (cancelada: blanco y tachado), hora inicio–fin, cliente, servicio y chip de estado si cabe. `aria-label` completo («09:30 a 09:50, Luis, Barba con Carlos, Confirmada»). Citas superpuestas (p. ej., una cancelada y otra nueva) se reparten en carriles dentro de la columna.
4. **Panel de detalle:** al elegir una cita se abre un panel a la derecha (escritorio, 360–400 px, sin tapar la cuadrícula) o una hoja inferior a pantalla casi completa (celular), con: cliente (nombre, teléfono con `tel:`), servicio, barbero, código BT, horario, precio de referencia, estado y **las mismas acciones de hoy** (`agenda-acciones`: transición principal, más acciones, Reprogramar, Cancelar, Ver cambios), con los mismos nombres accesibles. Cerrar con botón y con Esc; el foco vuelve al bloque. Tras una acción, la agenda se recarga como hoy.
5. **Semana:** escritorio: siete columnas de días con la misma cuadrícula (con «Todos», los bloques llevan el nombre del barbero); celular: lista por día como hoy, con los días vacíos agrupados.
6. **Celular (< 768), día:** tira horizontal de los 7 días de la semana (día y número, punto si hay citas) + lista cronológica de tarjetas (hora grande a la izquierda, barra de estado, cliente, servicio, barbero si «Todos»). Hoy: tarjeta **«Siguiente»** destacada arriba y separador «Ahora». Tocar abre la hoja de detalle.
7. **Vacío, carga y error:** «Sin citas para este día.» con acción «Nueva cita» si es ADMIN (enlace a la reserva asistida ya existente); esqueleto de la cuadrícula; error con «Reintentar».
8. **Accesibilidad:** la cuadrícula es una región con nombre; los bloques son botones enfocables en orden cronológico; el panel es `role="dialog"` (o `complementary` en escritorio) con título; foco visible; nada solo por color.
9. **Se conserva:** `WhatsAppProfesional` debajo, los diálogos (transición, cancelar, reprogramar, auditoría) con estilo nuevo, la recarga de todas las páginas de `/reservas`, el refresco desde el título (`TituloPagina.actualizarAgenda`) y los permisos que vienen en `reserva.permisos`.

## 8. Pruebas y verificación
- Por bloque: lint, unitarias y build del frontend (las ejecuta el coordinador); el implementador actualiza las pruebas de sus componentes sin debilitarlas.
- `npm run lint:estilos` sin infracciones al cerrar el encargo (incluido en `npm run lint` desde la integración de los cinco bloques).
- E2E completos (Chromium y Firefox), axe incluido, y el recorrido de **todas** las pantallas en celular (390×844) y escritorio (1440×900) con `e2e/v2-ui-rediseno.spec.ts`; capturas en `docs/v2/pruebas/v2-ui-rediseno/`.
- Reservas, permisos y separación entre barberías: `v2-acc-segunda-barberia.spec.ts`, `recorrido.spec.ts` y las pruebas de componentes.
- Revisión cruzada: Gemini revisa lo de Copilot; Codex repasa lo de Gemini y la base de Claude.

## 9. Registro
- **V2-DA-130 (28/11/2026):** sistema A como fuente única (tailwind.css); nombres definitivos de los roles (`--color-principal*`, `--color-superficie-2`, `--color-fondo-desactivado`, `--color-sobre-principal*`); se retiran `--color-verde*`, `--color-desactivado` y `--color-bt-gris-*`.
- **V2-DA-131 (28/11/2026):** se retira la preferencia «títulos en cursiva» (parte de V2-DA-125): el responsable eligió títulos rectos. Se borran `core/diseno/preferencia-titulos.*` y la regla `html[data-titulos='cursiva']`.
- **V2-DA-132 (28/11/2026):** comprobación automática de estilos (`tools/comprobar-estilos.mjs`); excepción única: el logotipo oficial de Google (`boton-google.ts`).
- **V2-DA-133 (28/11/2026):** presupuestos de `angular.json`: inicial 540 kB (aviso; antes 520) y estilos por componente 14/16 kB (antes 4/8): la Agenda visual (cuadrícula, semana con eje, celular y detalle) ocupa unos 12,6 kB.
