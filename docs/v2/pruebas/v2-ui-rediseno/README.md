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
| Unitarias (`ng test`) | 724 de 724 (los 5 de la preferencia de cursiva retirada ya no existen; hay pruebas nuevas de la Agenda, la leyenda, cancelar, Google y los estados vacíos) |
| Build de producción | OK, sin avisos de presupuesto |
| Recorrido de pantallas `e2e/v2-ui-rediseno.spec.ts` | Véase [`inventario.md`](inventario.md): pantallas en 390, 360 y 1440 px, con desborde horizontal y axe (serious/critical) comprobados en cada una |
| E2E de regresión (`recorrido`, `v2-11-bandeja`, `v2-acc-segunda-barberia`; Chromium y Firefox, 1440 y 360) | Véase §3 |
| APK de prueba (`android/generar.ps1 -Clave prueba`) | Firmada con la clave de **prueba** en `D:\Android\barberturno-twa-rediseno`: `themeColor` y `navigationColor` `#09090B`, fondo `#FAFAFA`, icono nuevo. **No se probó en un dispositivo**, porque no había ninguno conectado. La APK de distribución no se regeneró. |

## 3. Regresión funcional
(Se completa con el resultado de la ejecución final.)

## 4. Revisión visual independiente
(Se completa con el resultado de g156.)

## 5. Límites conocidos
- **Pantallas que no existen y no se crearon:** el inicio público, la recuperación de contraseña por correo, la lista de citas, la lista de clientes, Caja y Comisiones. Este encargo cubre las funciones existentes; la «recuperación» que existe es la contraseña temporal más «Cambiar contraseña».
- **Estados de Google:** «completar», «vincular» y «confirmar» requieren el flujo real de Google, que no está configurado (D2/D3). Solo se capturó el estado de error.
- **Agenda:**
  - en la tira de la semana del celular, los días no marcan si tienen citas, porque solo se cargan las del día elegido;
  - con muchos barberos, la vista «Todos» hace 2 peticiones de horarios por barbero (riesgo anotado en g152; un endpoint agrupado requeriría cambiar el servidor).
- **No se ejecutó la batería heredada `capturas.spec.ts` (V1):** se adaptó al panel de detalle y a los colores, pero sigue usando rutas de la versión 1.
