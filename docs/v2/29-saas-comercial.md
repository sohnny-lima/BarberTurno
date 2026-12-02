# V2-SAAS · Plataforma comercial: marca, web de ventas, alta de dueños, prueba y planes

> 29/11/2026 · Encargo del responsable (pegado en la sesión): convertir el producto en una plataforma SaaS comercial con marca propia, web de ventas, suscripciones y un piloto con dos negocios independientes (Barbería Elegant y Barbería Kusi). Rama de integración `tarea/V2-SAAS-plataforma` (worktree `BarberTurno-saas`), creada desde `tarea/V2-FN-funciones` (d0dcd98). **Sin push, sin merge a `main`, sin contrataciones y sin Azure.** Sistema visual A sin cambios (doc 27). Decisiones V2-DA-139…152.
>
> Este documento es **vinculante** para los bloques S1…S5 (§12). Si algo es imposible o contradice el código, el implementador lo anota como *Bloqueado (motivo)* y sigue con lo demás.

## 1. Investigación de la referencia (TotalBarber)

**Método.** REA 6.8.0 (servidor MCP ya registrado en Claude Code; ver §1.4) con `capture_browser_scenario` en Chromium sin sesión, más las capturas públicas del 28/11 (`.local/coordinacion/diseno/propuesta-bn-20261128/tb-capturas/`). **No hay sesión de prueba del panel privado** (`panel.totalbarber.app`): el pendiente D-5 sigue abierto. **Límite ético y contractual:** los términos de TotalBarber (§5, capturados el 29/11) prohíben «hacer ingeniería inversa, descompilar o intentar extraer el código fuente»; por eso el análisis estático de su JavaScript se detuvo tras un inventario de 8 rutas públicas (`ev_158ba2a8…`) y no se recuperó código, ni se enviaron formularios, ni se crearon cuentas. Todo lo demás es lo que ve cualquier visitante.

### 1.1 Observado (con evidencia REA)
| Tema | Observación | Evidencia |
|---|---|---|
| Web comercial | Navegación Inicio · Panel (`#demostracion`) · Beneficios · Barberías · Precios; botones «Iniciar sesión» y «Prueba Gratis». Titular «Controla tus ganancias y automatiza tus citas». Bloques: agenda inteligente, POS y comisiones, reportes, vista de reserva del cliente, multisucursal; carrusel de barberías clientes con enlace a su página pública. | `ev_61d18f9d…` |
| Precios | Tabla Prueba Gratis (S/0, 7 días, «No requiere tarjeta de crédito») · Plus S/40/mes («Más popular») · Pro S/79,90/mes («Facturación electrónica SUNAT incluida»). Filas: agenda, base de clientes y POS en los tres; reportes básicos/avanzados; multisucursal no / 2 / 4; barberos ilimitados, fidelización, cupones, reseñas y **perfil público solo de pago**; SUNAT, DNI/RUC, calendario Pro, caja chica, recordatorios WhatsApp y marketing masivo solo en Pro; soporte por WhatsApp (Plus) y prioritario 24/7 (Pro). | `ev_61d18f9d…` |
| Preguntas frecuentes | 8 preguntas: sin conocimientos técnicos; varias sucursales desde una cuenta; **sin límite de citas ni barberos**; funciona en el celular; los clientes no descargan nada; sin equipo especial; exportación de datos al cancelar; **tras los 7 días se elige Plus o Pro y no hay cargo automático porque no se pidió tarjeta**. | `ev_69f5d4fb…` |
| Alta del dueño | `/auth/register`: **un solo formulario** (nombre de la barbería, nombre, apellido, documento DNI, teléfono, correo, contraseña) → «Comenzar gratis». El inicio de sesión (`/auth/login`) separa «¿Eres cliente?» (`/auth/register-cliente`) de «¿Eres dueño?». | `ev_2ab7ecfe…` |
| Términos | Prueba de 7 días sin tarjeta; «Plan Pro» a S/40/mes o S/400/año (**contradice** la tabla de precios: Plus S/40, Pro S/79,90); cancelación en cualquier momento sin reembolso de periodos parciales; documento obligatorio DNI/CE/RUC del propietario; ley peruana, tribunales de Lima. | `ev_c050b821…` |
| Página pública | `totalbarber.app/{slug}`: pasos Servicio → Barbero → Fecha → Tus datos → Confirmar → Pagar; la disponibilidad se pide con POST (no se continuó). Una ruta inexistente muestra «Negocio no encontrado». | capturas 28/11, `ev_2ab7ecfe…` |

### 1.2 Inferido (no comprobado)
- El panel privado es otra aplicación en `panel.totalbarber.app` (texto de las ilustraciones); la web comercial y la página pública comparten el dominio raíz con *slugs* en la raíz.
- La prueba empieza al registrarse (el formulario dice «Empieza tus 7 días de prueba hoy mismo»); no se sabe si cuenta días naturales ni qué ve el dueño al vencer.
- El cobro de la suscripción parece manual o por enlace (botones «Suscribirse», sin tarjeta en la prueba); la pasarela es desconocida.

### 1.3 Desconocido
Configuración inicial guiada, creación de sucursales, invitación de trabajadores, agenda, clientes y reportes **por dentro**; qué se bloquea al vencer; renovación, cambio de plan y reactivación. Requiere D-5 (sesión de prueba del responsable en su navegador, observada en pasivo).

### 1.4 REA para los agentes
- **Claude Code:** registrado (`~/.claude.json` → `mcpServers.rea`, `rea-agents` 6.8.0 global con Node 24.22.2 de fnm). Funcionan `capture_browser_scenario` (lanzando Chrome) y `analyze_web_bundle` (CDP en 127.0.0.1).
- **Codex, Copilot y Gemini:** no tienen REA registrado. No hace falta para su papel (implementan sobre nuestro código y revisan diffs). Si se quisiera, el plan de solo lectura es `npx -y rea-agents@6.8.0 setup --client codex --dry-run --json` (o `copilot_cli`, `antigravity`), que el responsable debe aprobar antes de escribir configuración (CLAUDE.md: no cambiar configuraciones globales sin proponerlo).

## 2. Arquitectura multitenant

### 2.1 Auditoría del aislamiento actual (comprobado en el código de d0dcd98)
| Superficie | Mecanismo | Estado |
|---|---|---|
| Consultas y búsquedas | Base compartida; `negocio_id NOT NULL` + **RLS `ENABLE` + `FORCE`** en las 12 tablas de negocio; `app_negocio_actual()` falla cerrado; rol `barberturno_v2_app` sin `BYPASSRLS`; además, filtro explícito por negocio en los repositorios (V2-DA-…, doc 04 §3.3). Búsquedas de Citas y Clientes con escape `!` (V2-FN). | Cubierto por `AislamientoNegocioIT`, `AccesoCruzadoIT`, `ConsultasNegocioIT`, `SegundaBarberiaIT`, `ReservaBusquedaIT`. |
| Peticiones | `ResolutorNegocio` (slug → negocio, 404 si no existe) → autenticación con revalidación de membresía → `RolNegocioFilter` (403 sin papel local; 409 escrituras en negocio suspendido). Recursos ajenos → 404. | `RutasNegocioIT`, `PapelSolicitadoIT`, `SuspensionNegocioIT`. |
| Reportes y Excel | Mismos servicios con contexto de negocio y RLS. | `ReporteIT` + RLS. |
| Avisos | Tabla `notificacion` con RLS. | RLS. |
| Tareas en segundo plano | `EjecutorEnNegocio.ejecutar(negocioId, …)` abre contexto y transacción; el negocio sale del canal de la plataforma, nunca del contenido del mensaje. | `EjecutorEnNegocioTest`, `WebhookWhatsAppIT`. |
| Archivos | **No hay archivos subidos por negocio** (solo estáticos del frontend). El buzón local de correo de desarrollo no es por negocio. | Sin superficie. |
| Tablas de plataforma | `negocio`, `usuario`, `membresia`, `invitacion`, `canal_whatsapp`… sin RLS, acceso solo desde `platform`, `auth`, `tenancy`, `whatsapp`. Las nuevas `suscripcion` y `pago_suscripcion` (§6) entran aquí. | Revisión de S1. |

### 2.2 Comparación
| Criterio | Base compartida + `negocio_id` + RLS (actual) | Base por negocio | Híbrido |
|---|---|---|---|
| Coste | Un servidor y una base (≈ 13–15 USD/mes la base B1ms) | Una base (o servidor) por negocio; con 2 negocios ya duplica | El de la compartida + lo dedicado de cada cliente grande |
| Mantenimiento | Una migración Flyway para todos | Flyway × N, versiones divergentes, más conexiones | Dos caminos que probar |
| Seguridad | RLS forzada + filtro en código + rol sin `BYPASSRLS`: dos capas probadas | Aislamiento físico máximo | Máximo para los dedicados |
| Recuperación de datos | Copia global (PITR del servidor) + **exportación lógica por negocio** (§2.3) | Restaurar una base sin tocar las demás | Mixta |
| Escala | Holgada para cientos de barberías pequeñas | Mala por coste fijo | Buena |

**Recomendación (V2-DA-139):** seguir con la **base compartida con RLS** para Elegant, Kusi y los primeros clientes. Pasar a híbrido (base dedicada) solo si un cliente lo exige por contrato o por volumen; el diseño lo permite porque todo el acceso ya pasa por el contexto de negocio. Pendiente de construir (SAAS-P3): exportación y restauración lógica de un solo negocio (todas las tablas con su `negocio_id` y las filas de plataforma relacionadas), necesaria para devolver datos al cancelar y para recuperar un negocio sin restaurar a los demás.

### 2.3 Conceptos (V2-DA-140)
| Concepto | Qué es | Dónde vive |
|---|---|---|
| **Cuenta global** | Una persona: correo único, contraseña o Google, `rol_plataforma` opcional. | `usuario` |
| **Negocio** (empresa) | Una barbería independiente con su *slug*, marca, catálogo, equipo, clientes y reservas. **Elegant y Kusi son dos negocios**, no sucursales. | `negocio` (+ tablas con RLS) |
| **Sucursal** | Local físico de un negocio. **Hoy cada negocio tiene una sola sede implícita**; la multisede está pendiente (SAAS-P1) y no se anuncia. Cuando exista: `sucursal(negocio_id, …)` con RLS y `sucursal_id` en barbero, jornada, bloqueo y reserva. | — (pendiente) |
| **Membresía y rol** | Relación cuenta↔negocio con `PROPIETARIO`, `ENCARGADO` o `BARBERO`; el cliente es una **ficha** del negocio vinculada a la cuenta. Una persona puede ser encargada en Elegant y barbera o clienta en Kusi. | `membresia`, `cliente` |
| **Suscripción y plan** | Contrato del **negocio** con la plataforma (plan, modalidad, fechas). Paga el dueño. **No tiene relación con los pagos de los clientes por sus cortes** (que hoy no se registran; serían Caja, SAAS-P5). | `suscripcion`, `pago_suscripcion` (§6) |

## 3. Planes, precios y matriz honesta (V2-DA-141, V2-DA-142)
- **Se cobra por negocio (empresa)**, con una sede incluida; las sedes adicionales serán un complemento cuando exista la multisede (no se vende hoy). Motivo: es lo que entiende el dueño, coincide con la referencia y con nuestro modelo (un *slug*, un equipo).
- Precios en soles, IGV incluido (a confirmar con el contador del responsable, D-SAAS-3): **Prueba** S/0 durante 7 días sin tarjeta · **Plus S/40,00/mes** · **Pro S/79,90/mes**. Fuente única: el catálogo del servidor (`Plan`, §6.3) que publica `GET /api/planes`.

| Función | Estado real hoy | Prueba | Plus | Pro |
|---|---|---|---|---|
| Página pública de reservas propia (`/n/{slug}`) y reserva guiada | Disponible | ✔ | ✔ | ✔ |
| Agenda por día y semana, Citas con filtros, Mis citas y avisos en la app | Disponible | ✔ | ✔ | ✔ |
| Clientes con ficha e historial | Disponible | ✔ | ✔ | ✔ |
| Servicios, precios, horarios y bloqueos | Disponible | ✔ | ✔ | ✔ |
| Equipo con roles e invitaciones | Disponible | ✔ | ✔ | ✔ |
| Barberos activos | Disponible (límite en el servidor) | hasta 5 | hasta 5 | hasta 15 |
| Reporte de resumen y exportación a Excel | Disponible | ✔ | ✔ | ✔ |
| App instalable (PWA) | Disponible | ✔ | ✔ | ✔ |
| Acceso con Google | Implementado, **sin probar con Google real** (D2/D3) | no se anuncia | | |
| Recuperación de contraseña por correo | Implementada, **sin proveedor de correo** (D-FN-2) | no se anuncia | | |
| Bot de WhatsApp (menús e IA) | Solo Twilio Sandbox, **sin producción** | — | — | Próximamente |
| Recordatorios por WhatsApp | Pendiente | — | — | Próximamente |
| Varias sedes | Pendiente (SAAS-P1) | — | — | Próximamente |
| Caja y cobros a clientes | Pendiente (SAAS-P5) | — | — | Próximamente |
| Comisiones de barberos | Pendiente (SAAS-P6) | — | — | Próximamente |
| Facturación electrónica SUNAT, DNI/RUC | Pendiente (SAAS-P7) | — | — | Próximamente |
| Fidelización, cupones, reseñas, marketing masivo | No planificado | — | — | — |

**Valoración honesta:** el **Plus está listo para venderse** (cubre el núcleo de la referencia salvo POS y comisiones). **El Pro todavía no tiene funciones suficientes para justificar S/79,90**: hoy solo añade más barberos activos. Recomendación: publicarlo con su precio y sus filas marcadas «Próximamente», sin botón de compra («Avísenme cuando esté disponible»), y no cobrarlo hasta que existan al menos WhatsApp en producción y Caja o Comisiones. Caja, Comisiones y SUNAT **no se anuncian como disponibles**.

**Plan de desarrollo para igualar la referencia** (alcance, por prioridad): SAAS-P5 Caja (cobro de la cita al marcarla atendida, medio de pago, cierre diario; sin SUNAT) → SAAS-P6 Comisiones (porcentaje por barbero y servicio sobre lo cobrado; reporte mensual) → WhatsApp en producción (Tech Provider de Meta, doc 22 §9) con recordatorios *utility* → SAAS-P1 multisede (tabla `sucursal`, selector, reportes por sede) → SAAS-P7 SUNAT mediante un OSE/PSE autorizado (no emisión propia).

## 4. Ciclo de la suscripción (V2-DA-143…146)
- **Modalidades guardadas:** `PILOTO` (sin vencimiento; para Elegant, Kusi y los negocios que crea la plataforma), `PRUEBA` (fechas de prueba), `PAGADA` (hasta `periodo_fin`).
- **Estado efectivo**, calculado al leer con el `Clock` (sin tareas programadas, así no hay trabajo de fondo que aislar):
  `PILOTO` · `EN_PRUEBA` (ahora < `prueba_fin`) · `ACTIVA` (ahora < `periodo_fin`) · `EN_GRACIA` (`periodo_fin` ≤ ahora < `periodo_fin` + 3 días; solo pagadas) · `VENCIDA` (el resto). **Operativa** = todas menos `VENCIDA`.
- **Cuándo empiezan los 7 días:** al completar el alta del dueño (§7), en ese instante: `prueba_fin = ahora + 7 × 24 h`. **Nunca** al crear un negocio desde la plataforma (que nace `PILOTO`) ni en el piloto. El administrador de la plataforma puede iniciar la prueba de un negocio piloto de forma explícita (acción auditada).
- **Una sola prueba por cuenta:** una cuenta que ya es propietaria de un negocio que nació en prueba no puede iniciar otra (409 `PRUEBA_YA_USADA`).
- **Al vencer** (prueba o mensualidad tras la gracia): el personal **solo lee** (agenda, citas, clientes, reportes y exportación a Excel siguen; «su información es suya»); se rechazan con **409 `SUSCRIPCION_VENCIDA`** todas las escrituras del negocio **excepto** cancelar una reserva (`POST /api/reservas/{id}/cancelacion`), salir del equipo (`POST /api/equipo/salida`) y anular la renovación. La página pública sigue visible, pero no admite reservas nuevas ni altas de clientes (también son escrituras). Los datos se conservan; la retención y el borrado tras el vencimiento son una decisión pendiente (D-SAAS-5).
- **Renovación, cambio de plan y reactivación (cobro manual, V2-DA-146):** el dueño paga por Yape, Plin o transferencia a la cuenta que defina el responsable (D-SAAS-3) y el **administrador de la plataforma registra el pago**: plan y meses (1–12); el servidor calcula el importe con el catálogo y lo guarda como instantánea; el periodo empieza en `max(ahora, periodo_fin vigente)` y suma meses de calendario en la zona del negocio. Registrar un pago reactiva una suscripción vencida. Cambiar de plan sin pago (ajuste manual, prorrateo fuera del sistema) es otra acción auditada.
- **Cancelación:** el **propietario** marca «no renovar» (`cancelada = true`); conserva el servicio hasta `periodo_fin` (o `prueba_fin`) y luego vence. No hay reembolsos de periodos parciales (a validar en los términos, D-SAAS-4). Registrar un pago nuevo quita la marca.
- **Cobro manual frente a pasarela:** se empieza **manual**. Coste fijo 0 y sin integración; con decenas de clientes el trabajo de conciliación es asumible. Una pasarela con cargo recurrente (Culqi, Mercado Pago, Niubiz, Izipay) se evalúa a partir de unos 30 negocios de pago: comisión del orden del 3,44 % + IGV por pago con tarjeta nacional en Culqi según un tercero (sin confirmar en su tarifario oficial; §11). **Obligación propia:** cobrar suscripciones exige emitir boleta o factura de la plataforma ante SUNAT (D-SAAS-3), aparte de la función SUNAT para barberos.
- **Avisos de vencimiento:** banda en el panel (S5) desde 3 días antes. El correo queda pendiente del proveedor (D-FN-2).

## 5. Permisos del plan en el servidor (V2-DA-147)
1. **Filtro de suscripción** (en `RolNegocioFilter`, justo después de la comprobación de negocio suspendido): con negocio en contexto, método de escritura y suscripción no operativa → 409 `SUSCRIPCION_VENCIDA`, salvo las tres rutas permitidas de §4.
2. **Límite de barberos activos:** `ReglasNegocioService.limiteBarberosActivos()` devuelve `min(negocio.limite_barberos_activos, plan.limiteBarberos)`; así lo aplican `BarberoService` y la configuración existentes (409 actual al superar el cupo).
3. **Funciones por plan:** `PoliticaPlan.exigir(negocioId, Funcion)` lanza 409 `FUNCION_NO_INCLUIDA`. Hoy solo protege la conexión del canal de WhatsApp (`CanalWhatsAppService`, Pro o piloto). El procesador de mensajes entrantes ante una suscripción vencida queda pendiente (SAAS-P4; WhatsApp no está en producción).
4. Ocultar botones en el frontend es solo experiencia de usuario; la prueba de aceptación es la respuesta del servidor.

## 6. Contratos (S1)
### 6.1 Migración `V121__suscripciones.sql`
```sql
CREATE TABLE suscripcion (
    negocio_id bigint PRIMARY KEY,
    plan varchar(10) NOT NULL,
    modalidad varchar(10) NOT NULL,
    prueba_inicio timestamptz,
    prueba_fin timestamptz,
    periodo_fin timestamptz,
    cancelada boolean NOT NULL DEFAULT false,
    prueba_por bigint,                      -- cuenta que inició la prueba (regla de una prueba por cuenta)
    creada_en timestamptz NOT NULL,
    actualizada_en timestamptz NOT NULL,
    CONSTRAINT suscripcion_negocio_fk FOREIGN KEY (negocio_id) REFERENCES negocio(id),
    CONSTRAINT suscripcion_prueba_por_fk FOREIGN KEY (prueba_por) REFERENCES usuario(id),
    CONSTRAINT suscripcion_plan_valido CHECK (plan IN ('PLUS', 'PRO')),
    CONSTRAINT suscripcion_modalidad_valida CHECK (modalidad IN ('PILOTO', 'PRUEBA', 'PAGADA')),
    CONSTRAINT suscripcion_prueba_coherente CHECK (modalidad <> 'PRUEBA'
        OR (prueba_inicio IS NOT NULL AND prueba_fin > prueba_inicio)),
    CONSTRAINT suscripcion_pagada_coherente CHECK (modalidad <> 'PAGADA' OR periodo_fin IS NOT NULL)
);
CREATE INDEX suscripcion_prueba_por_ix ON suscripcion (prueba_por) WHERE prueba_por IS NOT NULL;
-- Los negocios existentes pasan a piloto: ninguno empieza a descontar días (encargo 29/11/2026).
INSERT INTO suscripcion (negocio_id, plan, modalidad, creada_en, actualizada_en)
SELECT id, 'PRO', 'PILOTO', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP FROM negocio;

CREATE TABLE pago_suscripcion (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    negocio_id bigint NOT NULL,
    plan varchar(10) NOT NULL,
    meses smallint NOT NULL,
    monto_centimos integer NOT NULL,
    moneda char(3) NOT NULL DEFAULT 'PEN',
    periodo_inicio timestamptz NOT NULL,
    periodo_fin timestamptz NOT NULL,
    medio varchar(15) NOT NULL,
    referencia varchar(80),
    registrado_por bigint NOT NULL,
    registrado_en timestamptz NOT NULL,
    CONSTRAINT pago_suscripcion_negocio_fk FOREIGN KEY (negocio_id) REFERENCES negocio(id),
    CONSTRAINT pago_suscripcion_registrado_fk FOREIGN KEY (registrado_por) REFERENCES usuario(id),
    CONSTRAINT pago_suscripcion_plan_valido CHECK (plan IN ('PLUS', 'PRO')),
    CONSTRAINT pago_suscripcion_meses_rango CHECK (meses BETWEEN 1 AND 12),
    CONSTRAINT pago_suscripcion_monto_positivo CHECK (monto_centimos > 0),
    CONSTRAINT pago_suscripcion_periodo_valido CHECK (periodo_fin > periodo_inicio),
    CONSTRAINT pago_suscripcion_medio_valido CHECK (medio IN ('YAPE', 'PLIN', 'TRANSFERENCIA', 'EFECTIVO', 'OTRO'))
);
CREATE INDEX pago_suscripcion_negocio_ix ON pago_suscripcion (negocio_id, registrado_en DESC);
```
Más, en la misma migración: los `GRANT` al rol de la aplicación con el mismo patrón que V109/V110 (`SELECT, INSERT, UPDATE` en `suscripcion`; `SELECT, INSERT` en `pago_suscripcion` y uso de su secuencia) y la ampliación del `CHECK` de `auditoria_plataforma` con las acciones `INICIAR_PRUEBA`, `CAMBIAR_PLAN` y `REGISTRAR_PAGO` (con `negocio_id NOT NULL` y `objetivo_id NULL`). Son tablas **de plataforma** (sin RLS): toda consulta desde una ruta de negocio filtra por el negocio del contexto. **Actualizado el 29/11 (S1):** un disparador `negocio_suscripcion_inicial` (`AFTER INSERT ON negocio`) crea la fila `PILOTO`/`PRO` de todo negocio nuevo, de modo que no puede existir un negocio sin suscripción (plataforma, demostración, piloto y pruebas); el alta del dueño la cambia a `PRUEBA` en la misma transacción. El rol de la aplicación no puede modificar ni borrar el histórico de `pago_suscripcion` (solo `SELECT, INSERT`; revisión Codex 175-1).

### 6.2 API
| Método y ruta | Quién | Cuerpo / respuesta |
|---|---|---|
| `GET /api/planes` | Público | `{ registroAbierto, diasPrueba, planes: [{ codigo: 'PLUS'\|'PRO', nombre, precioCentimos, moneda, limiteBarberos, funciones: string[] }] }` |
| `POST /api/registro-negocio` | Público (CSRF; **sin limitador de intentos**: tampoco existe en `/api/registro`, ver SAAS-P9) | `{ nombreNegocio, slug, nombre, correo, telefono?, password, aceptaTerminos: true }` → 201 `{ slug, nombre, pruebaFin }` + sesión iniciada (misma cookie que el registro) |
| `POST /api/mis-negocios` | Autenticado | `{ nombreNegocio, slug }` → 201 igual que arriba, sin crear cuenta |
| `GET /api/suscripcion` (bajo `/api/n/{slug}`) | `ADMIN` del negocio (propietario o encargado) | `SuscripcionDto { plan, modalidad, estado, operativa, pruebaFin?, periodoFin?, graciaFin?, cancelada, diasRestantes?, limiteBarberos, funciones }` |
| `POST /api/suscripcion/cancelacion` (bajo `/api/n/{slug}`) | Solo `PROPIETARIO` (otro rol → 403) | 204; idempotente |
| `GET /api/plataforma/negocios/{id}/suscripcion` | `ADMIN_PLATAFORMA` | `SuscripcionDto` + `pagos: [{ id, plan, meses, montoCentimos, moneda, periodoInicio, periodoFin, medio, referencia, registradoEn }]` |
| `POST /api/plataforma/negocios/{id}/suscripcion/prueba` | `ADMIN_PLATAFORMA` | 200 `SuscripcionDto`; solo desde `PILOTO` (si no, 409 `CONFLICTO`); auditoría `INICIAR_PRUEBA` |
| `PATCH /api/plataforma/negocios/{id}/suscripcion` | `ADMIN_PLATAFORMA` | `{ plan }` → 200 `SuscripcionDto`; auditoría `CAMBIAR_PLAN` |
| `POST /api/plataforma/negocios/{id}/suscripcion/pagos` | `ADMIN_PLATAFORMA` | `{ plan, meses, medio, referencia? }` → 201 `SuscripcionDto`; auditoría `REGISTRAR_PAGO` |

`GET /api/plataforma/negocios` añade `plan`, `estadoSuscripcion` y `vence?` a cada fila. Errores nuevos de `ErrorCodigo` (todos 409, mensajes en español): `SUSCRIPCION_VENCIDA`, `FUNCION_NO_INCLUIDA`, `REGISTRO_CERRADO`, `PRUEBA_YA_USADA`. Errores existentes: `SLUG_DUPLICADO`, `CORREO_DUPLICADO`, `VALIDACION`.

### 6.3 Catálogo y propiedades
- `enum Plan { PLUS(4000, 5), PRO(7990, 15) }` (céntimos, barberos) y `enum Funcion { RESERVAS_WEB, AGENDA, CLIENTES, REPORTES, EXPORTAR_EXCEL, EQUIPO, WHATSAPP }`: Plus todas menos `WHATSAPP`; Pro todas. `PILOTO` usa el plan guardado (los existentes, `PRO`). La prueba usa `PLUS`.
- Propiedades: `barberturno.saas.registro-abierto` (por defecto `false`; `true` en `dev` y `test`; el perfil `prod` no la activa sin decisión D-SAAS-6), `barberturno.saas.dias-prueba=7`, `barberturno.saas.dias-gracia=3`. Con el registro cerrado, `POST /api/registro-negocio` y `POST /api/mis-negocios` responden 409 `REGISTRO_CERRADO` y `GET /api/planes` publica `registroAbierto: false`.
- Paquete nuevo `pe.barberturno.billing` (`Plan`, `Funcion`, `Modalidad`, `EstadoSuscripcion`, `Suscripcion`, `PagoSuscripcion`, repositorios, `SuscripcionService`, `PoliticaPlan`, controladores y `dto/`). `PlataformaService.crear` inserta la suscripción `PILOTO`/`PRO` en la misma transacción.

## 7. Alta del dueño y configuración inicial (V2-DA-148)
- **Un solo formulario** como la referencia, sin documento de identidad (el DNI/RUC solo hará falta con SUNAT; minimizar datos): nombre de la barbería, dirección web (*slug*, propuesto a partir del nombre y editable), nombre, correo, teléfono opcional, contraseña, aceptación de términos y privacidad.
- En una transacción: cuenta (mismas reglas que `/api/registro`), negocio, membresía `PROPIETARIO` activa, suscripción `PRUEBA`/`PLUS` con `prueba_por` = la cuenta. Sesión iniciada. Si el correo ya tiene cuenta → 409 `CORREO_DUPLICADO` y la pantalla invita a ingresar y crear la barbería desde «Sus barberías» (`POST /api/mis-negocios`).
- Después del alta, la SPA lleva a **Primeros pasos** (`/n/{slug}/primeros-pasos`, S5): lista que lee las API existentes (servicios, horarios, barberos, enlace público) y enlaza a cada pantalla. Sin estado nuevo en el servidor.

## 8. Web comercial (V2-DA-149)
- Rutas: **`/para-barberias`** (web de ventas: presentación, beneficios, funciones disponibles, demostración con capturas reales, precios y comparación desde `GET /api/planes`, preguntas frecuentes, contacto), **`/registro-negocio`** (alta y prueba) y **`/terminos`** (borrador marcado como tal). `/` sigue siendo el inicio para encontrar una barbería (V2-DA-137) y `/n/{slug}` la página pública de reservas de cada negocio: así no cambian el `start_url` de la PWA ni los enlaces ya compartidos. Enlaces cruzados: el inicio y el pie ofrecen «¿Tiene una barbería?»; la web de ventas ofrece «Busco una barbería» e «Ingresar».
- Cuando exista dominio propio (D-SAAS-2), la raíz del dominio comercial puede servir `/para-barberias` sin cambiar la aplicación.
- Contenido honesto: solo funciones «Disponible» de §3; lo demás como «Próximamente». **Sin cifras inventadas** (clientes, valoraciones, citas gestionadas) ni testimonios. Contacto: solo los canales definidos en la marca; si no hay ninguno, «Pronto publicaremos nuestros canales de atención».
- Capturas reales: `docs/v2/pruebas/v2-fn/capturas/` copiadas a `frontend/public/comercial/` (optimizadas). Muestran la marca antigua y datos ficticios de demostración: se regeneran al elegir el nombre (SAAS-P8).

## 9. Marca (V2-DA-150, V2-DA-151)
### 9.1 Propuestas (dominios consultados el 29/11/2026 por RDAP/WHOIS; **un dominio libre no garantiza que la marca esté libre**: falta la búsqueda en INDECOPI, D-SAAS-1)
| Nombre | Motivo | .com | .app | .pe |
|---|---|---|---|---|
| **Turnofino** | «Turno» + «fino»: lo que vende (reservas ordenadas) con un tono de barbería cuidada; fácil de decir en Perú. | libre | libre | libre |
| **Cortafila** | «Corta la fila»: la promesa (sin colas ni esperas) en un juego de palabras. | registrado (07/2026) | libre | libre |
| **Sillón** | El sillón del barbero: cada reserva es un sillón ocupado; corto y memorable. | registrado | registrado (alternativa `sillonpro.app`/`.com`, libres) | libre |
| **Rasuro** | Verbo del oficio en primera persona; suena a marca propia. | registrado (04/2026) | libre | libre |
| **Navaja** | Herramienta icónica de la barbería clásica; muy reconocible. | registrado | registrado | libre |

Recomendación: **Turnofino** (los tres dominios libres y nombre descriptivo) o **Cortafila** (más memorable, sin `.com`). **Marca provisional mientras el responsable elige: «Turnofino», marcada en la interfaz como «nombre provisional»** (V2-DA-150).

### 9.2 Configuración centralizada
- Frontend: `src/app/core/marca/marca.ts` exporta `MARCA = { nombre, nombreCorto, provisional, eslogan, descripcion, correoContacto: null, whatsappContacto: null }`; las plantillas y el `Title` la usan. `frontend/tools/comprobar-marca.mjs` (en `npm run lint`) comprueba que `index.html`, `manifest.webmanifest` y la configuración de la TWA coinciden con `MARCA` y que no queda «BarberTurno» visible fuera de la lista de excepciones técnicas.
- Servidor: `barberturno.marca.nombre` (asunto y cuerpo de correos, textos del bot). Valor provisional igual al del frontend.

### 9.3 Mapa del cambio de nombre
| Superficie | Nombre visible (se cambia) | Identificador técnico (**no** se cambia ahora) |
|---|---|---|
| Web, aplicación y panel | Cabecera, pie, acceso, privacidad, perfil, Google, inicio público (12 apariciones en 7 archivos) → `MARCA` | Rutas, *slugs*, claves de `localStorage` (`ultima-barberia`…), nombres de paquetes |
| Títulos y metadatos | `<title>`, `Title` de cada ruta, `description` | — |
| PWA | `name`, `short_name`, `description` del manifiesto; iconos y pantalla de inicio con el símbolo, no con el texto | `id: "/"`, `start_url`, `scope` (cambiarlos rompe las instalaciones) |
| APK (TWA) | Nombre de la aplicación y de la pantalla de inicio | `applicationId`, clave de firma y `assetlinks.json`: **cambiar el paquete crea otra app** y obliga a reinstalar; se conserva hasta publicar en tienda con la marca definitiva |
| Correos y avisos | Remitente visible, asunto y firma (`barberturno.marca.nombre`) | Dirección de envío: depende del dominio (D-FN-2, D-SAAS-2) |
| Google (OAuth) | Nombre de la app en la pantalla de consentimiento | ID de cliente; las direcciones de retorno cambian **solo** con el dominio nuevo (añadirlas antes de retirar las viejas) |
| Documentación pública | README, web comercial, términos y privacidad | Documentos académicos (`docs/apf2/`, `entregables/`): no se tocan |
| Código y base | — | Paquete `pe.barberturno`, bases `barberturno_v2*`, roles, variables `BT_*`, Azure `barberturno-web-202610`: se mantienen (renombrarlos no aporta al cliente y arriesga datos) |

## 10. Piloto Elegant y Kusi (V2-DA-152)
- Entorno de pruebas local (base `barberturno_v2`, perfil `piloto`); **nunca** en Azure ni con datos de producción.
- Dos negocios independientes: `elegant` «Barbería Elegant» y `kusi` «Barbería Kusi», modalidad `PILOTO` (sin cuenta atrás). **Todos los datos son ficticios y se identifican como tales** («(ficticio)» en descripciones, correos `@ejemplo.test`, sin teléfonos de los negocios): no hay datos reales de los negocios ni se copian datos de otras plataformas donde pudieran figurar.
- Cada uno: propietario, encargado, 2–3 barberos y 4–6 clientes; 4–6 servicios con precio y duración; jornadas de lunes a sábado; un bloqueo; reservas pasadas (atendidas, canceladas, no asistió) y futuras.
- **Una persona en ambos con permisos distintos:** «Valeria (ficticia)» es ENCARGADA en Elegant y BARBERA en Kusi; «Diego (ficticio)» es cliente en ambos con historiales separados.
- Pruebas: recorrido completo por negocio e intentos cruzados (leer y modificar reservas, clientes, servicios, reportes y equipo del otro negocio con sesión de cada papel) → 404/403 sin filtración; la persona compartida ve en cada negocio solo lo de su papel.

## 11. Costes de operación (USD/mes; fuentes de §11.1; confirmar antes de contratar)
| Concepto | Piloto (2 negocios) | 30 negocios | Nota |
|---|---|---|---|
| App Service B1 | ≈ 13 | ≈ 13–26 | Ya medido en v1 |
| PostgreSQL Flexible B1ms | ≈ 13–15 | ≈ 15–30 (B2s) | Base compartida (§2) |
| Correo transaccional (Azure Communication Services) | < 1 | < 1 | ≈ 0,00025 USD por correo según la documentación de Microsoft (ejemplo «ilustrativo») |
| Dominio | ≈ 1–4 (prorrateado) | igual | `.pe` y `.com` |
| WhatsApp | 0 (Sandbox) | Lo paga cada barbería (doc 09 §2: 3,5–28 por negocio) | Meta por mensaje; Twilio añade su tarifa |
| IA | 0 | ≈ 1 por negocio con Haiku 5.5 | doc 09 §3 |
| Pasarela | 0 (cobro manual) | ≈ 3,44 % + IGV por cobro con tarjeta (Culqi, dato de tercero) | §4 |

Ingresos de referencia: 30 negocios × S/40 ≈ S/1200/mes frente a unos 30–60 USD de infraestructura.

### 11.1 Fuentes (29/11/2026)
Culqi: blog de KOM (2025) y tarifario oficial en PDF (<https://www.culqi.com/static/files/tarifario_abril_26.pdf>, cifras no legibles en la búsqueda). Mercado Pago Perú: sin tarifa publicada encontrada para suscripciones. Azure Email: <https://learn.microsoft.com/azure/communication-services/concepts/email-pricing>. Resto: doc 09.

## 12. Ejecución (reparto del 19/11/2026: implementan Copilot y Gemini; Codex revisa lo crítico; Claude coordina, prueba e integra; nadie aprueba lo suyo)
| Bloque | Alcance | Implementa | Revisa | Clase |
|---|---|---|---|---|
| **S0** | Este documento, ramas, mapa del cambio de nombre, inventario | Claude | Codex (lectura) | Simple |
| **S1** | §4–§7 en el servidor: migración, `billing`, filtro, límites, registro de dueño, plataforma, pruebas | Copilot | Codex + Gemini (diff) | **Crítica** |
| **S2** | `MARCA`, web comercial (§8), registro del dueño (pantalla), términos, comprobador de marca | Gemini | Copilot | Normal |
| **S3** | Piloto Elegant/Kusi (§10): aprovisionamiento con perfil `piloto` y pruebas de aislamiento | Gemini | Codex | Crítica (aislamiento) |
| **S5** | «Su plan» y banda de aviso, Primeros pasos, panel de suscripciones en la plataforma | Copilot | Gemini | Normal |

### 12.1 Estado (01/12/2026)
El bloque SaaS, incluidos SAAS-P3 (exportación/restauración por negocio) y SAAS-P9 (limitador de registro), está integrado en `main` y publicado en Azure. Producción ejecuta `a3258fc`, con Flyway 123, registro de dueños cerrado y 0 barberías. SAAS-P9 está implementado; para abrir el registro público solo queda la decisión D-SAAS-6. El cierre de la primera versión sigue en curso en `tarea/V2-CIERRE-correcciones`; (hash de publicación del cierre: pendiente). Se conservan como antecedente el reparto y los resultados de la ejecución original: `verify` 4286/0, E2E 124/124 y frontend 831/831. La fase 2 y sus pruebas están documentadas en [`30-saas-fase2-limitador-respaldo.md`](30-saas-fase2-limitador-respaldo.md) y [`pruebas/v2-saas/`](pruebas/v2-saas/README.md).

## 13. Pendientes del responsable
- **D-SAAS-1** ~~Nombre definitivo~~ **BarberIA (30/11/2026, V2-DA-164)**; queda la búsqueda y el registro en INDECOPI.
- **D-SAAS-2** Dominio y alojamiento de la web comercial; canales de contacto (correo y WhatsApp de la plataforma).
- **D-SAAS-3** Cuenta de cobro (Yape/Plin/transferencia), comprobantes SUNAT de la plataforma, IGV incluido o no.
- **D-SAAS-4** Términos de servicio y política de privacidad definitivos (el borrador de `/terminos` no es asesoría legal).
- **D-SAAS-5** Retención de datos tras el vencimiento; la exportación/restauración por negocio (SAAS-P3) ya está implementada.
- **D-SAAS-6** Única decisión pendiente para abrir el registro público en producción (`barberturno.saas.registro-abierto`); el limitador SAAS-P9 ya está implementado. El registro permanece cerrado hasta que se tome esta decisión.
- **D-SAAS-7** Datos reales de Elegant y Kusi (dirección, horarios, servicios, precios, equipo) para sustituir los ficticios, con su consentimiento.
- **D-5** Sesión de prueba del panel de TotalBarber para observarlo en pasivo.
- Ya abiertos: D-FN-1 (directorio), D-FN-2 (correo), Google real, APK en teléfono.

## 14. Decisiones
- **V2-DA-139** Base compartida con RLS como modelo inicial; híbrido solo por contrato o volumen; exportación lógica por negocio como pendiente (SAAS-P3). Motivo: coste, una migración, dos capas de aislamiento ya probadas.
- **V2-DA-140** Negocio ≠ sucursal: Elegant y Kusi son negocios; la sede es implícita hasta SAAS-P1.
- **V2-DA-141** Cobro por negocio con una sede incluida.
- **V2-DA-142** Matriz honesta: Plus vendible; Pro publicado con precio y funciones «Próximamente», sin compra, hasta tener WhatsApp en producción y Caja o Comisiones.
- **V2-DA-143** Estado de la suscripción calculado al leer con el `Clock`; sin tareas programadas.
- **V2-DA-144** La prueba empieza al completar el alta del dueño; los negocios de la plataforma y del piloto nacen `PILOTO`; una prueba por cuenta.
- **V2-DA-145** Vencida = solo lectura del personal (con exportación) y sin reservas nuevas; cancelar reservas y salir del equipo siguen permitidos.
- **V2-DA-146** Cobro manual registrado por la plataforma; importe calculado por el servidor y guardado como instantánea; meses de calendario en la zona del negocio.
- **V2-DA-147** Permisos del plan en el servidor: filtro de suscripción, límite efectivo de barberos `min(negocio, plan)`, `PoliticaPlan` por función.
- **V2-DA-148** Alta del dueño en un formulario, sin DNI; registro cerrado por defecto fuera de `dev`/`test`.
- **V2-DA-149** Web de ventas en `/para-barberias`; `/` y `/n/{slug}` no cambian.
- **V2-DA-150** Marca provisional «Turnofino», identificada como provisional, en una configuración central.
- **V2-DA-151** Se cambia el nombre visible; los identificadores técnicos (paquete TWA, `start_url`, bases, paquetes Java) se conservan.
- **V2-DA-164** (30/11/2026) Marca definitiva **BarberIA** en `MARCA`/`Marca.NOMBRE`, isotipo «B» de trazo (Zinc 950 + Zinc 50), iconos PWA/TWA regenerados, correo de recuperación con la marca; sin anunciar IA; identificadores técnicos sin cambios; TWA 1.1.0 (código 2) con la misma clave.
- **V2-DA-152** Piloto Elegant/Kusi solo local, con datos ficticios identificados y modalidad `PILOTO`.
- **V2-DA-153** (29/11, S1) Disparador de suscripción inicial `PILOTO` en V121 en lugar de insertarla en cada camino de creación; motivo: un negocio sin fila haría fallar el filtro de suscripción y la demo, el piloto y 15 fixtures creaban negocios por SQL.
- **V2-DA-154** (29/11, S1) La plataforma rechaza registrar pagos del plan Pro mientras rija V2-DA-142 (409 `CONFLICTO`); los negocios piloto conservan `PRO`.
- **SAAS-P9** Limitador de intentos para `/api/registro` y `/api/registro-negocio` (por IP y por correo) **antes de abrir el registro público** (D-SAAS-6); hoy el registro está cerrado fuera de `dev`/`test`.
