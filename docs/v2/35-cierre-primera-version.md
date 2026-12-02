# 35 · Cierre de la primera versión publicada de BarberIA

> 01/12/2026 · Encargo del responsable: cerrar los fallos del alcance actual sin abrir módulos nuevos, ejecutar las pruebas, integrar y desplegar las correcciones verificadas con respaldo previo, y entregar el recorrido de aceptación, los datos para activar Elegant y Kusi y la documentación final (incluidos Obsidian y Graphify).

## 1. Alcance y reparto
- **Base:** `main` 79c2e01; en producción, el código de `a3258fc` (Flyway 123, registro de dueños cerrado, 0 barberías).
- **Solo correcciones** de fallos reproducibles del alcance publicado. Fuera: Caja, Comisiones, multisede, cobro en línea, WhatsApp en producción y cualquier módulo nuevo.
- **Reparto (pedido del responsable):**
  - Codex: correcciones técnicas complejas, permisos, aislamiento e integridad.
  - Gemini: interfaz, recorridos completos, celular, accesibilidad y coherencia.
  - Copilot: código, pruebas, documentación y regresiones.
  - Claude: coordina, decide, prueba, integra y despliega.
  - Nadie aprueba su propio trabajo.

| Revisión | Agente | Resultado |
|---|---|---|
| Auditoría de permisos, aislamiento e integridad (195, solo lectura) | Codex | 2 fallos medios (§3, C-1 y C-2); sin fugas entre barberías |
| Código, pruebas, documentación y regresiones (c016, solo lectura) | Copilot | Sin defectos de código; 5 desfases documentales y 1 nota de pruebas (§3, D-1…D-6) |
| Recorridos visuales, celular y accesibilidad (g180, solo lectura, capturas frescas) | Gemini | (pendiente) |

## 2. Decisiones
- **V2-DA-172 (01/12/2026) · Invitaciones y suscripción vencida.** Aceptar una invitación o registrarse con ella es una escritura en el negocio. Con la suscripción vencida se rechaza con 409 `SUSCRIPCION_VENCIDA`, sin cambios: la invitación sigue pendiente y no se crean cuentas ni membresías. Se comprueba en el servicio porque esas rutas son globales y no pasan por el filtro de suscripción. **Motivo:** cumplir V2-DA-145 («vencida = solo lectura del personal»). Hallazgo C-1.
- **V2-DA-173 (01/12/2026) · Reducción de plan con barberos por encima del cupo.** Cambiar el plan, iniciar la prueba o registrar un pago toman primero el cerrojo de cupo de barberos (141414, negocio), el mismo que usan el alta, la reactivación, el equipo y la configuración. Después calculan el límite efectivo `min(negocio, plan nuevo)`. Si hay más barberos activos que ese límite, se rechaza sin cambios parciales. No hay desactivaciones automáticas: el dueño decide a quién desactivar. **Motivo:** el límite efectivo de V2-DA-147 debe cumplirse también al bajar de plan y ante carreras con un alta. Hallazgo C-2.

## 3. Fallos y correcciones
| # | Origen | Fallo | Corrección | Commit | Pruebas |
|---|---|---|---|---|---|
| C-1 | Codex 195 | Una invitación emitida antes del vencimiento permitía unirse a un negocio con la suscripción vencida | V2-DA-172 | | |
| C-2 | Codex 195 | Bajar de plan (o una carrera alta/cambio) podía dejar más barberos activos que el cupo | V2-DA-173 | | |
| D-1…D-5 | Copilot c016 | README raíz, índice de `docs/v2`, backlog y `tareas.md` desactualizados respecto a lo publicado; cifra 896/898 | Actualización documental del cierre | | — |
| D-6 | Copilot c016 | Las configuraciones de capturas y de sistema de diseño no entran en el E2E por defecto | Documentado en §6 (no son pruebas de regresión funcional) | | — |
