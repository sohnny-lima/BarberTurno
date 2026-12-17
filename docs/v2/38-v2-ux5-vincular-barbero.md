# V2-UX5 · Vincular como barbero a alguien del equipo (14/12/2026)

> Encargo del responsable (14/12/2026): resolver, antes de un piloto real, el pendiente técnico del [doc 35](35-cierre-primera-version.md) §8 (auditoría 198, hallazgo 5).
> **Estado:** integrado en `main` (`3857808`) y publicado en Azure el 17/12/2026, con autorización del responsable.

## 1. Problema
Para dar perfil de barbero a una persona con cuenta (el propietario que también corta, o un barbero que aceptó una invitación), el diálogo «Nuevo barbero» pedía el identificador interno del usuario. Ese número no aparece en ninguna pantalla y el texto hablaba solo de administradores.

## 2. Decisión
- **V2-DA-185 (14/12/2026) · Elegir a la persona por su nombre.** El tipo de alta «Persona que ya está en el equipo» muestra un selector con nombre, rol y correo. Propone al personal con acceso activo que aún no tiene perfil de barbero, activo o inactivo: un perfil inactivo se reactiva, no se duplica.
  - **Sin cambios de API, datos ni permisos.** La lista combina `GET /equipo` y `GET /barberos?incluirInactivos=true`, ya disponibles para quien gestiona la barbería; se cruzan por el correo, único por cuenta.
  - **El filtro es solo una ayuda para elegir.** El servidor sigue validando el alta: 404 sin acceso activo al negocio y 409 `CONFLICTO` si ya tiene perfil o su cuenta está inactiva. En ambos casos la lista se vuelve a cargar.
  - Alternativa descartada: añadir `usuarioId` a `BarberoDto`, que cambiaba el contrato sin necesidad.

## 3. Comportamiento
| Situación | Qué ve el gestor |
| --- | --- |
| Hay personas sin perfil | Selector «Persona del equipo»; la persona conserva su cuenta, su contraseña y su rol |
| Todas tienen perfil | «No hay nadie por vincular» e indicación de invitar desde Equipo; no se puede guardar |
| La lista no carga | Mensaje de error y «Reintentar» |
| El servidor rechaza a la persona (404 o 409; por ejemplo, ya la vinculó otro gestor o su cuenta está inactiva) | Mensaje del servidor, selección vacía, lista actualizada y especialidad conservada |

## 4. Verificación
| Comprobación | Resultado (14/12/2026) |
| --- | --- |
| Interfaz | 924 pruebas unitarias, 0 fallos (tras la revisión); lint, formato y compilación correctos; paquete inicial de 524,77 kB, sin cambios |
| E2E | Recorrido principal en Chromium: 21/21 a 360 px y 21/21 a 1440 px, antes y después de la revisión, con axe sin infracciones en el diálogo nuevo. Dos intentos anteriores no llegaron a probar el cambio porque el equipo estaba saturado por otras tareas |
| Servidor | Sin cambios de código; no se repitió `mvnw verify` |
| Revisión independiente | Gemini g196 (diff-first): sin hallazgos de severidad alta ni media. Corregidos 3 de los 4 de severidad baja: tras un 404/409 se vacía la selección aunque la persona siga en la lista; la nota del selector pasa a `mat-hint`, enlazada para lectores de pantalla; y más pruebas (botón bloqueado con error, 404, 422 sin recarga, rol y correo en la lista). Aceptado el 4.º: el E2E no envía el vínculo para no alterar el escenario del recorrido; el alta vinculada la cubren las pruebas del servidor |
| No ejecutado | Firefox, las demás baterías E2E y celular físico |

## 5. Despliegue (17/12/2026)
- **Paquete:** SHA-256 `52db02df89008020c9b67116883d593b8a54018708024cc7421c8d2e37192c83`, construido de `3857808` en una copia limpia. Sin migraciones: Flyway sigue en 124.
- **Respaldo previo:** esquema, datos, base completa, ajustes y paquete anterior (UX4, `d6412ab0…`) en `.local/respaldo-ux5-20261217/`; la reversión (`revertir.ps1`, solo el paquete) se ensayó antes del corte.
- **Corte (hora de Lima):** parada 02:23:15, arranque 02:23:51 y salud `UP` 02:29:04 (6 min); 0 barberías en producción.
- **Comprobado en producción:** las 29 comprobaciones pasan, incluida la nueva «versión UX5 servida» y el manifiesto PWA renovado. La regla temporal del cortafuegos se retiró.
