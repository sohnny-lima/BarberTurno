# BarberIA · Documentación de la versión multibarbería publicada

> **Estado actual (17/12/2026):** la V2 multibarbería está integrada en `main` y publicada en Azure. Producción ejecuta `3857808` (V2-UX5, desde el 17/12/2026), con Flyway 124, registro de dueños cerrado y 0 barberías. Las fechas, ramas y estados de propuesta que aparecen en los documentos siguientes describen su contexto histórico y no el estado actual de publicación. El cierre de la primera versión se sigue en [35 · Cierre de la primera versión publicada](35-cierre-primera-version.md).

## 1. Qué es la V2 publicada
BarberIA es una plataforma para varias barberías independientes, con datos separados por negocio y roles de plataforma y de negocio. La versión publicada ofrece reservas y gestión web bajo las mismas reglas de disponibilidad e integridad de v1. WhatsApp está disponible solo en Sandbox; la IA, el correo SMTP y Google no están configurados para producción. El registro público de dueños permanece cerrado. La visión y el alcance originales se conservan en [01 · Visión y alcance](01-vision-alcance.md).

## 2. Documentos
| # | Documento | Contenido |
|---|---|---|
| 01 | [Visión y alcance](01-vision-alcance.md) | Visión, actores, objetivos, MVP por fases, funciones aplazadas, supuestos y **decisiones pendientes del responsable (P2-01…P2-09)** |
| 02 | [Requisitos](02-requisitos.md) | Herencia de v1, V2-RF, V2-RN, V2-RNF y casos V2-CP |
| 03 | [Auditoría de impacto](03-auditoria-impacto.md) | Tablas, consultas, bloqueos, seguridad, frontend y pruebas de v1 afectados (auditoría de Codex 075) y respuesta a cada riesgo |
| 04 | [Arquitectura y modelo de datos](04-arquitectura-datos.md) | Módulos, DDL propuesto, RLS, contexto de negocio, concurrencia, WhatsApp, IA y entornos |
| 05 | [Roles y permisos](05-roles-permisos.md) | Rol de plataforma, membresías, fichas de cliente y matriz completa |
| 06 | [Flujos](06-flujos.md) | Alta de barbería, invitaciones, recuperación, varios negocios, conexión del número, WhatsApp de punta a punta, derivación y fallos |
| 07 | [Decisiones](07-decisiones.md) | V2-DA-01…18 con alternativas descartadas |
| 08 | [Pruebas, migración y reversión](08-pruebas-migracion-reversion.md) | Niveles de prueba, batería de aislamiento, evaluación de conversaciones, entorno aislado, migración futura, reversión y preservación de v1 |
| 09 | [Costes](09-costes.md) | WhatsApp, IA, alojamiento y requisitos de Meta, con fuentes y supuestos |
| 10 | [Backlog](10-backlog.md) | V2-01…V2-17 con dependencias y criterios, **recomendación de MVP** y **primera tarea (V2-01)** |
| 11 | [V2-08 · Entrada de WhatsApp](11-v2-08-whatsapp-entrada.md) | Alcance, estado de P2-05, contrato de datos e interfaces, reparto Claude/Codex por archivos y criterios CH-1…CH-9 |
| 18 | [V2-18 · PWA y TWA](18-v2-18-pwa-twa.md) | PWA (caché segura, sin conexión, actualizaciones, Atrás, móvil) y preparación de Android con TWA; reparto y criterios CP-1…CP-10 |
| 21 | [V2-CONS · Consolidación en `main`](21-v2-consolidacion.md) | Integración de la V2 en `main`, correcciones finales, auditoría de permisos y de producción, firma de distribución de Android, despliegue y vuelta atrás |
| 22 | [V2-REAL · Uso real](22-v2-uso-real.md) | Administrador sin negocio inicial, limpieza de la demostración en producción, CP-5, aviso de privacidad real y estado de WhatsApp |
| 25 | [V2-ACC · Acceso, reservas y Google](25-v2-acceso-rediseno.md) | Decisiones V2-DA-121…129: alta en otra barbería, borrador de reserva, retorno OAuth, Google fase 1 |
| 26 | [V2-UI · Propuestas de sistema de diseño](26-propuesta-sistema-diseno.md) | Comparación A Zinc + Figtree, B Neutral + Inter y C Stone + Manrope sobre pantallas reales; contraste verificado |
| 27 | [V2-UI · Sistema de diseño A y rediseño completo](27-sistema-diseno.md) | Fuente única de tokens, patrones de componentes, Agenda visual, comprobación de estilos y evidencias en `pruebas/v2-ui-rediseno/` |
| 28 | [V2-FN · Inicio público, Citas, Clientes y recuperación de acceso](28-funciones-inicio-citas-clientes-recuperacion.md) | Contratos, permisos, pruebas y dependencias externas (correo, directorio); evidencias en `pruebas/v2-fn/` |
| 29 | [V2-SAAS · Plataforma comercial](29-saas-comercial.md) | Investigación de la referencia, arquitectura multitenant, planes y suscripciones, alta del dueño, web de ventas, marca y piloto Elegant/Kusi |
| 30 | [V2-SAAS · Fase 2: limitador y respaldo](30-saas-fase2-limitador-respaldo.md) | Limitador de intentos de registro y exportación/restauración aislada de un negocio |
| 31 | [V2-SAAS · Propuestas de nombre para la plataforma](31-propuestas-marca.md) | Alternativas de marca y decisión de nombre BarberIA |
| 32 | [V2-SAAS · Observación de la referencia y lista para publicar](32-observacion-referencia-y-publicacion.md) | Observación de referencia y preparación para la publicación |
| 33 | [V2-UX · Mejoras de interfaz guiadas por el paquete de referencia](33-mejoras-ux-referencia.md) | Propuestas de experiencia de usuario y alcance de los bloques UX |
| 34 | [V2-UX3 · Contacto por WhatsApp, notas del cliente y ayuda por pantalla](34-v2-ux3-contacto-notas-ayuda.md) | Contrato y decisiones de UX3 |
| 35 | [Cierre de la primera versión publicada de BarberIA](35-cierre-primera-version.md) | Correcciones, validación y cierre de la versión publicada |
| 36 | [Plan de monitoreo y mantenimiento](36-monitoreo-mantenimiento.md) | Registros ECS, herramientas, métricas clave, tareas programadas, respaldos verificados y procedimientos (Proyecto Final) |
| 37 | [V2-UX4 · Reserva más visual: fotos, transiciones y WhatsApp](37-v2-ux4-reserva-visual.md) | Contrato y decisiones de UX4 |
| 38 | [V2-UX5 · Vincular como barbero a alguien del equipo](38-v2-ux5-vincular-barbero.md) | Selector de personas en el alta de barberos |
| — | [Incidencias de v1](incidencias-v1.md) | Defectos de `main`/Azure detectados al trabajar en v2, registrados aparte y sin corregir desde v2 (INC-V1-01) |

## 3. Reglas históricas de trabajo en la rama v2
Las siguientes reglas describen el flujo de desarrollo anterior a la consolidación de la V2 en `main`; se conservan como registro, no como estado actual de ramas o publicación.
- **Precedencia** (como v1): requisitos (`02`) > arquitectura (`04`, `05`, `07`) > backlog (`10`) > código. Lo que v2 no redefine se hereda de `docs/requisitos.md` y `docs/arquitectura.md`.
- **Ramas:** integración en `v2`; tareas en `tarea/V2-NN-…` desde `v2`; `main` es v1 académica en freeze y sus correcciones se integran hacia `v2` con `git merge main` (V2-DA-01).
- **Migraciones** de v2 en el rango `V100+` (`08-pruebas-migracion-reversion.md` §6.1).
- **No se tocan** desde v2: `docs/apf2/`, `entregables/`, las evidencias de v1, Azure ni las bases locales de v1.
- **Agentes:** Claude coordina, diseña y revisa; Codex implementa; Gemini revisa en solo lectura las tareas críticas (todas las de aislamiento, permisos, WhatsApp e IA). Un único implementador activo.

## 4. Revisiones de esta especificación
| Fecha | Revisor | Alcance | Resultado |
|---|---|---|---|
| 21/10/2026 | Codex (encargo 075, solo lectura) | Auditoría de impacto del código de v1 | Incorporada en `03`; hallazgo nuevo convertido en V2-RN-16 |
| 21/10/2026 | Gemini 3.8 Flash (g038, solo lectura, *diff-first* `efd52aa..620e155`, repositorio sin cambios) | Modelo de aislamiento, permisos y WhatsApp | `CON HALLAZGOS` 10 (2 defectos de diseño medios/altos, 3 riesgos, 5 de coherencia), **todos validados y aplicados**: conversación previa a la ficha (`conversacion.wa_id`, `cliente_id` anulable, purga a 30 días); `invitacion.barbero_id`; el encargado solo gestiona barberos (R2-08, V2-RF-03/05); `negocio_id` en tres pasos en `V100`; anular la operación vigente al proponer otra; ciclo de vida de `conversacion.estado`; FK de `operacion_pendiente` a la ficha; referencias corregidas |
| 22/10/2026 | Responsable | Especificación completa | **Dirección aprobada**; autorizada solo V2-01, con los ajustes V2-DA-19…22 |
| 23/10/2026 | Gemini 3.8 Flash (g039c y g040, solo lectura) | Código de V2-01 y sus correcciones | `APROBADO` ambas; los tres matices de g039c → V2-DA-23 y CA-13 (`10-backlog.md` §4) |
