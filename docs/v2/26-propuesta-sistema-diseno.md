# 26 · Propuesta de sistema de diseño en negro, blanco y grises (V2-UI E5)

**Fecha:** 28/11/2026 · **Estado:** propuesta. El responsable elige entre A, B y C (decisión D-UI-1, §7). **Rama:** `tarea/V2-UI-E5-sistema-diseno`, creada desde `tarea/V2-UI-primera-version`. **No se integra ni se despliega.**

El responsable pidió precisar el diseño antes de extenderlo al resto de pantallas, con un sistema completo y coherente. Aquí se comparan tres propuestas sobre las mismas pantallas reales:
- A · Zinc + Figtree;
- B · Neutral + Inter;
- C · Stone + Manrope.

Las tres usan títulos rectos. La galería con las capturas, el muestrario y el contraste es privada y se enlaza en el informe al responsable.

## 1. Referencias consultadas (28/11/2026)
| Referencia | Qué se tomó | Cómo se comprobó |
|---|---|---|
| shadcn/ui, Theming (`ui.shadcn.com/docs/theming`) | El nombre y el papel de las variables: `background`, `card`, `popover`, `primary`, `secondary`, `muted`, `accent`, `destructive`, `border`, `input`, `ring`, `chart-1…5` y `sidebar-*`; un radio base del que salen los demás; los colores base Neutral, Stone, Zinc, etc. | Página leída. `/colors` y `/create` se generan en el navegador y no dejaron leer sus valores. |
| Paletas Zinc, Neutral y Stone | Los valores exactos de 50 a 950 (OKLCH). Son las bases de color de shadcn. | `node_modules/tailwindcss/theme.css`, Tailwind CSS **4.3.3**, el que usa el proyecto. |
| tweakcn (`tweakcn.com/editor/theme`, `github.com/jnsahaj/tweakcn`, Apache-2.0) | La estructura del editor: colores por grupo (primario, secundario, acento, base, tarjeta, *popover*, apagado, destructivo, borde, campo y anillo, gráficos 1–5, barra lateral), tipografía y «otros». | Página leída. No se leyó el detalle de las pestañas de tipografía y sombras. |
| Radix Colors (`github.com/radix-ui/colors`, MIT; npm `@radix-ui/colors` **3.0.0**) | La semántica de 12 pasos: 1 fondo de la aplicación, 2 fondo sutil, 3–5 fondo de elementos (normal, hover, activo), 6–8 bordes (sutil, de control, hover), 9–10 sólido y su hover, 11–12 texto bajo y alto. | Página «Understanding the scale» leída. |
| Fontsource (`fontsource.org`) | `@fontsource-variable/figtree`, `inter` y `manrope`, **5.3.0**, OFL-1.1. Pesos: Figtree 300–900, Inter 100–900, Manrope 200–800 (sin cursiva, que no hace falta con títulos rectos). | `npm view` y el paquete descargado (`files/*-latin-wght-normal.woff2`; el subconjunto `latin` cubre á, é, ñ, ¿ y ¡). |

## 2. Cómo se compararon
- `frontend/e2e/sistemas/generar.mjs` es la **fuente única de valores**. Convierte las paletas OKLCH a hexadecimal, asigna los roles y genera:
  - `a.css`, `b.css` y `c.css`: el CSS que se inyecta;
  - `sistemas.json`: los valores del muestrario;
  - `docs/v2/pruebas/v2-ui-sistemas/contraste.md`: la verificación de contraste.
- `frontend/e2e/v2-ui-sistemas.spec.ts` (configuración `playwright.ui-sistemas.config.ts`) inyecta cada propuesta sobre la **misma compilación** de la aplicación y recorre cinco pantallas, en celular (390 × 844) y escritorio (1440 × 900):
  - iniciar sesión;
  - reserva: servicio elegido, día y hora, y confirmar;
  - Inicio del panel del encargado.

  La fuente se sirve desde el mismo origen porque la CSP solo admite `font-src 'self'`. La prueba comprueba que la fuente cargó y que las cifras tabulares funcionan.
- **Límite:** en las capturas cambian los colores, la fuente, los radios, las sombras de los diálogos, los pesos de títulos y botones, el espaciado de letras y el trazo de los iconos. Los **tamaños** de letra siguen escritos en cada componente: la escala tipográfica de §4 se aplicará al adoptar la propuesta (§6).

## 3. Roles comunes (lo que no cambia entre propuestas)
Cada propuesta aplica estos roles a su escala de grises (pasos de la paleta). Equivalencias:
- **Radix:** 1 = `50`, 3 = `100`, 6 = `200`, 7 = `450`, 9 = `900`, 12 = `950`.
- **shadcn:** `background` = fondo, `card` = superficie, `muted` = superficie 2, `border` = línea, `input` = borde de campo, `ring` = foco, `primary` = principal.

| Rol | Paso | Uso |
|---|---|---|
| Fondo de la aplicación | 50 | Detrás de las tarjetas |
| Superficie (tarjeta, diálogo, barra lateral) | blanco | Contenido |
| Superficie 2 | 100 | Filtros, resúmenes, hover de filas, botón secundario, fondo de selección |
| Línea | 200 | Separadores y bordes de tarjeta |
| Borde de campo | 450 (intermedio entre 400 y 500) | Campos, franjas y botón de contorno: ≥ 3:1 (WCAG 1.4.11) |
| Texto principal | 950 | |
| Texto secundario | 600 | ≥ 4,5:1 sobre todas las superficies |
| Texto terciario y marcador de posición | 500 | ≥ 4,5:1 sobre blanco y sobre el fondo |
| Texto deshabilitado | 400 | Exento (WCAG 1.4.3). El botón deshabilitado usa el 500 sobre el 100 para seguir siendo legible |
| Principal → hover → activo | 900 → 800 → 700 | Texto en 50 |
| Secundario → hover → activo | 100 → 200 → 300 | Texto en 950 |
| Foco | Contorno de 3 px en 950 con 2 px de separación | Estándar del proyecto, comprobado por los E2E |
| Selección | Borde de 2 px en 950 + fondo 100 + símbolo ✓ | Nunca solo el color |
| Velo de diálogo | 950 al 48 % | |

**Estados de cita**, con el texto en el color y el fondo indicados, siempre con icono y texto:

| Estado | Texto | Fondo |
|---|---|---|
| Pendiente | `#92400E` | `#FEF3C7` |
| Confirmada | 950 | 100 |
| En atención | `#1E40AF` | `#DBEAFE` |
| Completada | `#166534` | `#DCFCE7` |
| Cancelada | 600 sobre blanco, tachada | blanco |
| No asistió | `#991B1B` | `#FEE2E2` |

**Avisos**, siempre con icono:

| Aviso | Texto | Fondo | Borde |
|---|---|---|---|
| Error | `#991B1B` | `#FEF2F2` | `#FECACA` |
| Advertencia | `#92400E` | `#FFFBEB` | `#FDE68A` |
| Confirmación | `#166534` | `#F0FDF4` | `#BBF7D0` |
| Información | `#1E40AF` | `#EFF6FF` | `#BFDBFE` |

El error de campo usa `#B91C1C`.

**Gráficos:** el orden fijo es `#2370CD`, `#D9601F`, `#00897A`, `#6A4CE2` y `#C2417A`. Pasó el validador de paletas (banda de luminosidad, croma, separación para daltonismo ≥ 8, visión normal ≥ 15 y ≥ 3:1 sobre blanco). Siempre se muestran con leyenda y con etiquetas directas. Los grises no sirven para series categóricas (el validador los rechaza) y los colores de estado no se reutilizan como series.

**Espaciado:** base de 4: 4, 8, 12, 16, 20, 24, 32, 40, 48 y 64. **Objetivos táctiles:** al menos 44 px; el botón principal mide 48.

## 4. Las tres propuestas
| | A · Zinc + Figtree | B · Neutral + Inter | C · Stone + Manrope |
|---|---|---|---|
| Carácter | Cercana y redonda | Precisa y sobria | Cálida y editorial |
| Grises | Zinc: matiz frío (≈ 286°) muy leve | Neutral: gris puro, sin matiz | Stone: matiz cálido (≈ 50–70°) |
| Fondo · texto · principal | `#FAFAFA` · `#09090B` · `#18181B` | `#FAFAFA` · `#0A0A0A` · `#171717` | `#FAFAF9` · `#0C0A09` · `#1C1917` |
| Fuente | Figtree, la actual | Inter | Manrope |
| Pesos: título, subtítulo, cuerpo, etiqueta, botón, cifra | 800, 700, 400, 600, 650, 750 | 700, 600, 400, 500, 600, 600 | 800, 700, 500, 600, 700, 800 |
| Espaciado de letras: títulos, cuerpo | −0,01 em, 0 | −0,022 em, −0,006 em | −0,02 em, 0 |
| Radios: campo, tarjeta, día, diálogo | 12, 16, 14, 20 | 8, 12, 10, 14 | 10, 14, 12, 18 |
| Botones | Píldora | Rectángulo de 8 px | Píldora |
| Sombras | Tarjeta sin sombra (borde). Flotante: `0 1px 2px` + `0 8px 24px` al 6–8 %. Diálogo: `0 24px 48px -12px` al 28 % | Tarjeta sin sombra. Flotante: `0 4px 12px` al 8 %. Diálogo: `0 16px 40px` al 16 % | Tarjeta: `0 1px 2px` al 5 %. Flotante: `0 2px 6px` + `0 12px 28px`. Diálogo: `0 24px 56px -16px` al 30 %, todas cálidas |
| Iconos (SVG en línea, rejilla de 24, extremos redondeados) | Trazo 1,75 | Trazo 1,5 | Trazo 2 |

**Escala tipográfica (tamaño/interlineado en px)**, común a las tres:

| Nivel | Tamaño/interlineado | Notas |
|---|---|---|
| Display | 32/38 | 40/46 en escritorio |
| Título | 28/34 | |
| Subtítulo | 20/28 | |
| Sección | 17/24 | |
| Cuerpo | 16/24 | 16 como mínimo en los campos: evita el zoom de iOS |
| Pequeño | 14/20 | |
| Etiqueta | 13/16 | |
| Botón | 15/20 | |
| Cifra grande | 36/40 | La hora del tique |
| Cifra en tablas | 14/20 | |

Las cifras siempre son tabulares. Las tres fuentes las tienen: lo comprobó la prueba de capturas.

**Contraste:** todas las combinaciones que usan las pantallas cumplen en las tres propuestas. El detalle está en `docs/v2/pruebas/v2-ui-sistemas/contraste.md`; los mínimos más justos están en la galería.

## 5. Recomendación del arquitecto: A · Zinc + Figtree
1. **Encaja con quien más usa la aplicación.** El cliente reserva desde el celular. Figtree es redonda y cercana; sus botones en píldora y sus esquinas amplias coinciden con las imágenes de referencia del responsable y con la primera versión ya revisada.
2. **No pierde nada en el panel.** Figtree tiene cifras tabulares, comprobadas en la prueba, y el peso 750 en las cifras da a las horas y los totales la presencia que piden la agenda y el tique.
3. **Es la opción más barata y con menos riesgo.** No añade dependencias, no cambia el tamaño de los paquetes ni las métricas de texto sobre las que ya pasan los E2E y axe. El trabajo de adopción (§6) se reduce a los tokens, los tamaños y los colores escritos a mano.
4. **Zinc frente a Neutral:** la diferencia es mínima, un matiz frío de croma ≤ 0,017 que se percibe solo en los grises medios. Da un negro algo más nítido junto a las fotos. Si el responsable prefiere un gris absolutamente neutro, se puede cambiar Zinc por Neutral dentro de A sin tocar nada más. Los dos pasan el mismo contraste.

**Por qué no B ni C:**
- **B** (Inter) es la más precisa para tablas densas, pero es también la más genérica. Sus botones rectangulares la alejan de las referencias del responsable.
- **C** (Manrope) tiene más carácter y calidez, pero su letra ancha ocupa más espacio en 390 px (pasos del *stepper*, franjas horarias, chips) y el gris piedra tiende al beis junto a fotos frías.

En los dos casos habría que añadir y probar una fuente nueva.

## 6. Adaptación a Angular, sin cambiar de *framework*
Cuando el responsable elija, se hará una tarea de capa visual con un responsable por archivo. Seguirá en el freeze: solo presentación.
1. **Tokens** en `frontend/src/tailwind.css` (`@theme static`):
   - primitivas `--color-bt-*` con la escala elegida y su paso 450;
   - roles con nombres definitivos, como `--color-fondo`, `--color-superficie`, `--color-superficie-2`, `--color-linea`, `--color-borde-control`, `--color-texto`, `--color-texto-2`, `--color-texto-3`, `--color-principal`, `--color-principal-hover`, `--color-principal-activo`, `--color-foco` y `--color-seleccion-*`. Los `--color-verde*` se retiran tras sustituir sus usos;
   - estados, avisos y `--color-grafico-1…5`;
   - `--radius-*`, `--sombra-*`, `--texto-*` (tamaño e interlineado) y `--peso-*`.
2. **Angular Material** (`styles.scss`):
   - `mat.theme` con la familia elegida;
   - `mat.theme-overrides`, `button-overrides`, `form-field-overrides`, etc., apuntando a los roles: forma de los botones, diálogo, menú, *stepper* y conmutadores;
   - la paleta de `theme-colors.scss` regenerada con la escala elegida.
3. **Fuente:**
   - Figtree (A): nada que añadir;
   - Inter o Manrope (B o C): `@fontsource-variable/inter` o `@fontsource-variable/manrope` 5.3.0, con `@font-face` del subconjunto `latin` (como Figtree hoy) y retirada de Figtree. Comprobar que el presupuesto de estilos de `angular.json` sigue cumpliéndose.
4. **Tamaños:** sustituir los `font-size` escritos en los componentes (unos 120: 14, 13, 18, 16, 15, 24, 28 px…) por los tokens de la escala.
5. **Colores escritos a mano** que hoy no siguen los tokens:
   - `features/admin/catalogo.scss`;
   - `features/bandeja-whatsapp/bandeja.scss`;
   - `features/agenda/whatsapp-profesional.scss`;
   - `core/pwa/avisos-pwa.ts`.

   Pasan a los roles de avisos y estados.
6. **Iconos:** el trazo de la propuesta en todos los SVG en línea, que hoy usan 1,8 o 2.
7. **Pruebas:**
   - las de componentes y los E2E existentes;
   - axe, que ya se ejecuta en los E2E;
   - el foco de 3 px (prueba 13);
   - capturas nuevas para el responsable con `v2-ui-revision.spec.ts`.
8. **Fuera de alcance:** el modo oscuro, porque la aplicación no lo tiene. La escala lo permitiría con los pasos inversos, validados aparte.

## 7. Decisión pendiente
- **D-UI-1:** elegir A, B o C, o una combinación explícita; por ejemplo, la paleta de una con la fuente o los radios de otra. Hasta entonces, el resto de pantallas no se rediseña.

## 8. Resultado de las capturas (28/11/2026)
- 3 propuestas × 5 pantallas en celular (pantalla visible y página completa) y escritorio: 45 PNG en `docs/v2/pruebas/v2-ui-sistemas/capturas/`. Las cinco pantallas son iniciar sesión, servicio elegido, día y hora, confirmar e Inicio del panel.
- **Fuente efectiva comprobada:** la prueba falla si la fuente de la propuesta no carga. Las tres cargaron y las tres tienen cifras tabulares: «1111» y «0000» miden lo mismo con `tabular-nums`.
- **Problemas encontrados al capturar:**
  - la CSP (`font-src 'self'`) bloqueaba la fuente en `data:` y por eso se sirve desde el mismo origen;
  - Chrome no sustituía la cara de `Figtree Variable` aunque los descriptores fueran iguales, así que se usa una familia propia;
  - un fotograma del *stepper* a medio animar parecía un desborde en B y C. El diagnóstico (elementos fuera de 390 px: ninguno) lo descartó, y ahora se captura sin animaciones en curso.
- **Deuda visible para la adopción:** unos 15 componentes escriben `border-radius: 999px` y unos 120 `font-size` en píxeles. En B se forzó el radio de 8 px en botones y navegación para que la comparación fuera fiel.
