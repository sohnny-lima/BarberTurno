# V2-UI E6 · Rediseño completo con el sistema A (Zinc + Figtree) — evidencias

- **Decisión:** D-UI-1 del responsable (28/11/2026): propuesta A completa: grises Zinc, Figtree, títulos rectos, botones en píldora y tarjetas sin sombra, en todas las pantallas existentes. Caja y Comisiones quedan fuera, porque no existen.
- **Contrato:** [`../../27-sistema-diseno.md`](../../27-sistema-diseno.md) (V2-DA-130…133).
- **Rama:** `tarea/V2-UI-E6-rediseno` (worktree `D:\Proyectos\BarberTurno-rd`), desde E1b `5453e4a` y E5 `52a1ca3`.
- **Límites:** sin push, sin merge a `main` y sin despliegue en Azure. Es solo presentación: no hay cambios de servidor, de API ni de permisos.

## 1. Quién hizo qué

| Bloque | Alcance | Implementó | Revisó |
|---|---|---|---|
| Base | Tokens (`tailwind.css`), Material (`styles.scss`), paleta M3 Zinc, comprobación de estilos, PWA/TWA, iconos | Claude | Codex 171 (2 hallazgos, corregidos) |
| A · Acceso | Ingresar, registro, Google, cambiar contraseña, privacidad, Mi cuenta, Sus barberías, papel, sin acceso, próximamente | Copilot c011 y c014 | Gemini g154b: aprobado |
| B · Cliente | Página de la barbería y reserva, reserva asistida, Mis citas, avisos (panel, diálogo y PWA), cancelar, chip de estado | Gemini g150 y g155 | Codex 171 |
| C · Agenda | Agenda visual por columnas, semana, celular, panel de detalle y diálogos | Copilot c012 y c012b; Claude (compilación, zona Lima, correcciones de g152 y Codex 172) | Gemini g152 (7 hallazgos) y Codex 172 (7 hallazgos), todos corregidos |
| D · Administración | Servicios, barberos, horarios y bloqueos, reportes, usuarios | Gemini g151 y g155 | Codex 171 (leyenda, corregida) |
| E · Esqueleto y gestión | Lateral agrupado, barra inferior del dueño, Inicio, Equipo, Invitaciones, Configuración, aceptación, WhatsApp, plataforma, piezas compartidas | Copilot c013, c013b y c014; Claude («Mi cuenta», diálogo de riesgo) | Gemini g153b: aprobado |
| Visual | Todas las capturas | — | Gemini g156 (resultado en §4) |

## 2. Pruebas

| Prueba | Resultado |
|---|---|
| `npm run lint` (ESLint, `tsc` de los E2E y `comprobar-estilos.mjs`) | OK; sin valores visuales escritos a mano en `src/app` |
| Unitarias (`ng test`) | **724 de 724** (se retiraron las 5 de la preferencia de cursiva; hay pruebas nuevas de la Agenda —posición, carriles, bloqueos de varios días, carrera de carga, cancelación, filtro A→B→Todos, foco, semana—, de la leyenda, de cancelar, de Google y de los estados vacíos) |
| Build de producción | OK, sin avisos de presupuesto |
| Recorrido de pantallas `e2e/v2-ui-rediseno.spec.ts` | **15 de 15**: 58 pantallas o estados en 390 y 360 px y 56 en 1440 px, **sin desborde horizontal y sin infracciones graves o críticas de axe**. Detalle en [`inventario.md`](inventario.md) |
| E2E de regresión (`recorrido`, `v2-11-bandeja`, `v2-acc-segunda-barberia`; Chromium y Firefox, 1440 y 360) | **96 de 96** sobre el commit final (véase §3) |
| E2E de la PWA (`playwright.pwa.config.ts`) | **30 de 30** (manifest `#09090B`/`#FAFAFA`, reflujo a 320 px, zoom al 200 %, axe y objetivos táctiles) |
| APK de prueba (`android/generar.ps1 -Clave prueba`) | Firmada con la clave de **prueba** en `D:\Android\barberturno-twa-rediseno`: `themeColor` y `navigationColor` `#09090B`, fondo `#FAFAFA`, icono nuevo. **No se probó en un dispositivo**, porque no había ninguno conectado. La APK de distribución no se regeneró. |

## 3. Regresión funcional
La batería cubre la reserva en tres pasos, la reprogramación y la cancelación del cliente, las transiciones de la Agenda (iniciar, completar, confirmar), la reprogramación y la auditoría del administrador, los horarios y bloqueos, los reportes y su exportación, los permisos (cliente expulsado de la administración, barbero sin cancelar ni reprogramar, 404 ante recursos ajenos), la bandeja de WhatsApp y la **separación entre barberías** (segunda barbería con la misma cuenta, aislamiento 404). No se cambió ninguna llamada a la API ni ninguna regla: los permisos siguen viniendo de `reserva.permisos`.

Resultado sobre el commit final: **96 de 96** en Chromium y Firefox, a 1440 y 360 px.
- **Corregido durante la verificación:**
  - prueba 12: los días vacíos de la semana no se veían en el celular;
  - prueba 13: el salto al contenido quedaba bajo la cabecera con la barra inferior nueva;
  - PWA CP-8: el `h1` oculto de 0 px;
  - prueba 03: un localizador del E2E.
- **Intermitente, ya existía:** la prueba 04 midió una vez el formulario de rango de bloqueos justo después de cambiar el tamaño de la ventana (30 px de ancho) y superó en las otras dos ejecuciones de su proyecto.

## 4. Revisión visual independiente
- **Gemini g156:** aprobado, sobre 22 capturas (acceso, Mis citas, Inicio y administración).
- **Gemini g156b:** revisó las 88 restantes, con la Agenda, el visitante y la reserva. Encontró 3 hallazgos, todos corregidos:
  - citas de 30 minutos con la tercera línea cortada;
  - el panel de detalle sobre la cabecera;
  - el foco rectangular dentro de campos redondeados. El foco de 3 px se mantiene, con las esquinas redondeadas.

  Uno de sus puntos («el panel tapa columnas») no se reproduce en las capturas: la agenda ya deja sitio al panel.
- **Revisiones de código:**
  - Codex 171 (base y bloques de Gemini): 2 hallazgos;
  - Gemini g152 (Agenda): 7 hallazgos;
  - Codex 172 (correcciones de Claude en la Agenda): 7 hallazgos;
  - Gemini g153b (esqueleto y gestión) y g154b (acceso): aprobados.

  Todos los hallazgos se corrigieron, con pruebas.

## 5. Límites conocidos
- **Pantallas que no existen y no se crearon:** el inicio público, la recuperación de contraseña por correo, la lista de citas, la lista de clientes, Caja y Comisiones. Este encargo cubre las funciones existentes; la «recuperación» que existe es la contraseña temporal más «Cambiar contraseña».
- **Prueba intermitente:** la prueba 04 (véase §3).
- **Estados de Google:** «completar», «vincular» y «confirmar» requieren el flujo real de Google, que no está configurado (D2/D3). Solo se capturó el estado de error.
- **Agenda:**
  - en la tira de la semana del celular, los días no marcan si tienen citas, porque solo se cargan las del día elegido;
  - con muchos barberos, la vista «Todos» hace 2 peticiones de horarios por barbero (riesgo anotado en g152; un endpoint agrupado requeriría cambiar el servidor).
- **No se ejecutó la batería heredada `capturas.spec.ts` (V1):** se adaptó al panel de detalle y a los colores, pero sigue usando rutas de la versión 1.
