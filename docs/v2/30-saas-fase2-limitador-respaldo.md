# V2-SAAS · Fase 2 · Limitador de registro y exportación/restauración de un negocio

> 29/11/2026 · Encargo del responsable: «continúa con el limitador de registro y la exportación/restauración de un negocio, verificando que no afecte al otro». Rama de integración `tarea/V2-SAAS-plataforma`. Sin push, sin merge a `main`, sin Azure. Decisiones V2-DA-155…160. Cierra SAAS-P9 y SAAS-P3 de [29](29-saas-comercial.md).

## 1. Limitador de intentos de registro (SAAS-P9)
### 1.1 Alcance
Rutas: `POST /api/registro` (también `/api/n/{slug}/registro`, que el resolutor presenta como `/api/registro`), `POST /api/registro/google`, `POST /api/registro-negocio`, `POST /api/mis-negocios` y `POST /api/invitaciones/{token}/registro`. **No** cambia el inicio de sesión (ya tiene RN-25) ni la recuperación (V2-DA-134).

### 1.2 Reglas (V2-DA-155)
Tres capas independientes. Cada intento cuenta **antes** de procesarse, termine bien o mal:
| Capa | Clave | Límite por defecto | Motivo |
|---|---|---|---|
| IP | `request.getRemoteAddr()` (ya resuelta por `forward-headers-strategy: framework`) | 5 en 15 min y 20 en 24 h | Frena ráfagas de una misma conexión |
| Correo | correo normalizado (minúsculas, sin espacios), guardado como SHA-256 | 3 en 1 h | Una IP falsificada con `X-Forwarded-For` no evita este límite |
| Global | todas las altas | 60 en 1 h | Red de seguridad ante muchas IP; protege BCrypt y la base |
| Cuenta (`/api/mis-negocios`) | id de la cuenta autenticada | 3 en 24 h | Evita crear negocios en serie |

Al superar cualquiera: **429 `DEMASIADOS_INTENTOS`** («Demasiados intentos. Vuelva a intentarlo más tarde.»), cabecera `Retry-After` en segundos y **ningún efecto** en la base. El mensaje no dice qué capa saltó ni si el correo existe.

### 1.3 Diseño (V2-DA-156)
- **En memoria**, ventana fija por clave con el `Clock` inyectado y limpieza de claves vencidas (mapa acotado, como máximo 50 000 claves: si se llena, se purgan primero las vencidas y después se rechaza como la capa global). Motivo: un solo nodo en Azure (B1) y coste 0. **Límite conocido:** con varias instancias cada una cuenta por separado; si se escala, pasar a una tabla o a Redis (anotado como pendiente).
- Capa IP y global en un filtro `LimitadorRegistroFilter` de la cadena de seguridad, antes de la autenticación y después del resolutor de negocio. Capas correo y cuenta en los servicios (`AuthService.registrar`, `RegistroNegocioService`, registro de invitado y de Google), con el mismo componente `LimitadorRegistro`, para no leer el cuerpo en el filtro.
- Propiedades `barberturno.seguridad.limite-registro.{ip-15min, ip-24h, correo-1h, global-1h, cuenta-24h, max-claves}` con los valores de §1.2. **Actualizado (implementación):** el perfil `test` los sube a 100 000 porque decenas de suites registran cuentas desde 127.0.0.1; `LimitadorRegistroIT` fija los valores reales con `@TestPropertySource`.
- **Orden (revisión Codex 178):** el filtro va **después de CSRF** (una petición sin token válido no cuenta) y comprueba **primero el tope global** (agotado, no reserva claves de IP); con el mapa lleno la purga se hace como mucho una vez por minuto. **Limitación conocida:** alguien con muchas IP y tokens CSRF válidos puede agotar el tope global y frenar las altas durante una hora; mitigación futura: un captcha en el alta (decisión del responsable, servicio externo).
- **Registro de invitado:** solo capas IP y global; el correo es el de la invitación y el token ya es secreto de un solo uso.
- **Implementación:** Gemini g172 (componente, filtro, excepción) cortado por cuota; Claude completó registro del filtro, llamadas en servicios, propiedades y pruebas.
- Registro en log: solo la capa y un resumen anonimizado (sin IP completa ni correo).

## 2. Exportación y restauración de un negocio (SAAS-P3)
### 2.1 Para qué
- Devolver al dueño **toda** su información al cancelar (complementa el Excel) — D-SAAS-5.
- **Recuperar un negocio** dañado o borrado por error sin restaurar la base entera ni tocar a los demás negocios.

### 2.2 Formato (V2-DA-157)
JSON UTF-8 `barberturno-negocio/1`:
```json
{ "formato": "barberturno-negocio/1", "exportadoEn": "…", "versionEsquema": "121",
  "negocio": { …fila de negocio… },
  "tablas": { "servicio": [ {…}, … ], "barbero": […], …, "suscripcion": […], "pago_suscripcion": […] },
  "usuariosReferenciados": [ { "id": 7, "correo": "…" } ] }
```
- Incluye **todas las tablas con columna `negocio_id`** (descubiertas en `information_schema`, como `tools/v2/limpiar-demo.sql`), la fila de `negocio` y las de `suscripcion`/`pago_suscripcion`.
- **No** incluye la tabla `usuario` (cuentas globales compartidas entre negocios; contiene hashes de contraseña): solo la lista de ids y correos referenciados. Tampoco secretos: los campos cifrados de `canal_whatsapp` salen como `null` y el canal queda inactivo al restaurar (se vuelve a conectar).
- Valores con su tipo JSON natural; instantes en ISO-8601 UTC; `bytea` en Base64; `jsonb` como objeto.

### 2.3 Exportar
`GET /api/plataforma/negocios/{id}/exportacion` (`ADMIN_PLATAFORMA`): descarga `negocio-{slug}-{fecha}.json` (`Content-Disposition: attachment`, `Cache-Control: no-store`), auditada con la acción nueva `EXPORTAR_NEGOCIO` (migración `V122`, solo amplía el `CHECK` de `auditoria_plataforma`). Lee cada tabla **dentro del contexto del negocio** (RLS) y en una transacción de solo lectura con aislamiento `REPEATABLE READ` (instantánea coherente).

### 2.4 Restaurar (V2-DA-158)
**Solo por línea de órdenes**, nunca por la API: `RestauracionNegocioRunner` con el perfil `restauracion` y las propiedades `barberturno.restauracion.archivo` y `barberturno.restauracion.confirmar-slug` (debe coincidir con el *slug* del archivo). Se conecta con el **rol propietario** (`BT_FLYWAY_USER`/`BT_FLYWAY_PASSWORD`), porque la aplicación no puede borrar pagos ni suscripciones.
1. Valida el formato y que `versionEsquema` sea la versión actual de Flyway (si no, aborta sin cambios).
2. Comprueba que existen todos los `usuariosReferenciados` con el mismo id y correo; si falta alguno, aborta y los lista (no crea cuentas).
3. En **una transacción**, con `app.negocio_id` del negocio y bloqueo de su fila de `negocio`: borra las filas actuales de ese negocio en orden inverso de dependencias (calculado con las FK), inserta o actualiza la fila de `negocio`, inserta las filas exportadas en orden de dependencias con `OVERRIDING SYSTEM VALUE` (conserva los ids) y ajusta las secuencias (`setval` al máximo).
4. Si el disparador `negocio_suscripcion_inicial` crea una fila al insertar el negocio, se sustituye por la exportada.
5. Sale con código 0 e imprime los recuentos por tabla (sin datos personales); ante cualquier error, `ROLLBACK` y código distinto de 0.

### 2.5 Garantía de no afectar a otros negocios (V2-DA-159)
Toda sentencia de borrado o inserción lleva `WHERE negocio_id = :id` o el id del propio negocio, y la prueba compara una **huella** (SHA-256 de todas las filas de todas las tablas con `negocio_id`, más las filas de `negocio`, `suscripcion` y `pago_suscripcion`) de cada otro negocio antes y después.

### 2.6 Correcciones tras la revisión (Codex 179/180)
- **V2-DA-161** La exportación excluye `operacion_pendiente`, `evento_whatsapp_entrante`, `turno_ia` y `llamada_ia` (colas de minutos, cargas crudas del webhook y trabajo de IA en curso; contienen nonces y capacidades). La restauración borra las del negocio y no inserta ninguna. El historial (`conversacion`, `mensaje_whatsapp`) se conserva; sus botones quedan inertes.
- **V2-DA-162** El archivo debe traer exactamente las tablas esperadas, cada una como arreglo; si falta, sobra o cambia de tipo, se aborta **antes del primer cambio** (un archivo sin `pago_suscripcion` ya no borra el histórico).
- **V2-DA-163** Con el perfil `restauracion` no corre ninguna tarea programada (`@EnableScheduling` pasa a `ConfiguracionProgramador` con `@Profile("!restauracion")`) y el runner cierra la aplicación con código 0/1.
- Sin `setval` (no se revierte con `ROLLBACK`): en la misma base los ids nunca superan su secuencia; si un id del archivo la supera, se aborta («el archivo no procede de esta base»).
- Cada id de usuario referenciado en las filas debe figurar en `usuariosReferenciados` con su correo y coincidir con la base.

### 2.7 Procedimiento (responsable)
1. Exportar desde la plataforma: `GET /api/plataforma/negocios/{id}/exportacion` (descarga JSON; guardarlo fuera del servidor, contiene datos personales de clientes).
2. Para recuperar: **suspender el negocio** en la plataforma (bloquea sus escrituras), y en un proceso aparte con las variables de producción: `java -jar barberturno.jar --spring.profiles.active=prod,restauracion --server.address=127.0.0.1 --server.port=0 --barberturno.restauracion.archivo=RUTA --barberturno.restauracion.confirmar-slug=SLUG` (los argumentos explícitos de servidor prevalecen sobre `SERVER_PORT`/`SERVER_ADDRESS` heredados de Azure; revisión Codex 181) (el perfil `restauracion`, el último, liga el servidor a 127.0.0.1 en un puerto libre, sin tareas programadas ni administrador inicial; revisión Codex 180). Termina con código 0 y los recuentos por tabla, o 1 sin cambios.
3. Reactivar el negocio en la plataforma.

## 3. Pruebas exigidas
- `LimitadorRegistroTest` (unitaria con `Clock`): ventanas, vencimiento, claves independientes, tope de claves.
- `LimitadorRegistroIT`: la sexta alta desde la misma IP en 15 min → 429 con `Retry-After` y sin cuenta creada; otra IP → 201; cuarto intento con el mismo correo desde IP distintas (`X-Forwarded-For`) → 429; tope global; `/api/mis-negocios` por cuenta; el inicio de sesión no se ve afectado.
- `ExportacionNegocioIT`: con Elegant y Kusi sembrados (piloto o fixture propia), la exportación de Elegant contiene sus filas de todas las tablas y **ninguna** de Kusi; sin hashes de contraseña ni secretos; 403 para un propietario; auditoría.
- `RestauracionNegocioIT`: exportar Elegant → modificar y borrar datos de Elegant (reservas, servicios, una membresía) → restaurar → Elegant igual a la exportación (misma huella) y **huella de Kusi idéntica** antes y después; versión de esquema distinta → aborta sin cambios; usuario referenciado ausente → aborta sin cambios; *slug* de confirmación distinto → aborta; restaurar dos veces seguidas es idempotente.

## 4. Decisiones
- **V2-DA-155** Limitador de registro en tres capas (IP, correo, global) más cuenta; 429 `DEMASIADOS_INTENTOS` sin revelar la capa.
- **V2-DA-156** Limitador en memoria con el `Clock`; válido para un solo nodo; pasar a almacenamiento compartido si se escala.
- **V2-DA-157** Exportación JSON por negocio sin la tabla `usuario` ni secretos.
- **V2-DA-158** Restauración solo por línea de órdenes, con el rol propietario, en una transacción y con confirmación del *slug*.
- **V2-DA-159** Garantía de no afectar a otros negocios demostrada por huella antes/después.
- **V2-DA-160** La restauración exige la misma versión de esquema y las mismas cuentas; restaurar en otra base con cuentas distintas queda fuera de alcance.
