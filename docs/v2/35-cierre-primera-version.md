# 35 · Cierre de la primera versión publicada de BarberIA

> 01/12/2026 · Encargo del responsable: cerrar los fallos del alcance actual sin abrir módulos nuevos, ejecutar las pruebas, integrar y desplegar las correcciones verificadas con respaldo previo, y entregar el recorrido de aceptación, los datos para activar Elegant y Kusi y la documentación final (incluidos Obsidian y Graphify).

## 1. Alcance y reparto
- **Base:** `main` 79c2e01; en producción, el código de `a3258fc` (Flyway 123, registro de dueños cerrado, 0 barberías).
- **Solo correcciones** de fallos reproducibles del alcance publicado. Fuera: Caja, Comisiones, multisede, cobro en línea, WhatsApp en producción y cualquier módulo nuevo. **Sin migraciones nuevas** (Flyway sigue en 123).
- **Reparto (pedido del responsable):**
  - Codex: correcciones técnicas complejas, permisos, aislamiento e integridad.
  - Gemini: interfaz, recorridos completos, celular, accesibilidad y coherencia.
  - Copilot: código, pruebas, documentación y regresiones.
  - Claude: coordina, decide, prueba, integra y despliega.
  - Nadie aprueba su propio trabajo.
- **Incidencia:** Codex agotó su cuota a las 22:39, durante el encargo 196 (se renueva el 05/12/2026). Antes dejó en commits las dos correcciones y sus pruebas focales. Claude completó el `verify` y aplicó las observaciones de la revisión. La comprobación técnica de las notas de Obsidian, que iba a hacer Codex, la hizo Claude.

| Revisión | Agente | Resultado |
|---|---|---|
| Auditoría de permisos, aislamiento e integridad (195, solo lectura) | Codex | 2 fallos medios (C-1 y C-2); sin fugas entre barberías |
| Código, pruebas, documentación y regresiones (c016, solo lectura) | Copilot | Sin defectos de código; 5 desfases documentales y 1 nota de pruebas (D-1…D-6) |
| Recorridos visuales, celular y accesibilidad (g180a/b/c, 123 capturas frescas) | Gemini | 53 hallazgos; validados y corregidos los de §3.1 |
| Correcciones C-1/C-2 de Codex (c018 y g181, diff) | Copilot y Gemini | Copilot: aprobado. Gemini: 1 medio y 2 bajos (C-3) |
| Correcciones de interfaz de Claude (c019, diff) | Copilot | 1 prueba faltante, añadida en `3ce2339` |
| Revisión visual de las correcciones (g184 y g185, capturas del build corregido y del definitivo) | Gemini | U-1…U-7 corregidas (U-5 tras el retoque `4eb58ea`, Copilot c023: aprobado); sin regresiones. Una captura de Primeros pasos en celular salió a medio cargar (tiempo del script, no del producto) |

## 2. Decisiones
- **V2-DA-172 (01/12/2026) · Invitaciones y suscripción vencida.** Aceptar una invitación o registrarse con ella es una escritura en el negocio. Con la suscripción vencida se rechaza con 409 `SUSCRIPCION_VENCIDA`, sin cambios: la invitación sigue pendiente y no se crean cuentas ni membresías. Se comprueba en el servicio porque esas rutas son globales y no pasan por el filtro de suscripción. **Motivo:** cumplir V2-DA-145 («vencida = solo lectura del personal»). Hallazgo C-1.
- **V2-DA-173 (01/12/2026) · Reducción de plan con barberos por encima del cupo.** Cambiar el plan, iniciar la prueba o registrar un pago toman primero el cerrojo de cupo de barberos (141414, negocio), el mismo que usan el alta, la reactivación, el equipo y la configuración. Después calculan el límite efectivo `min(negocio, plan nuevo)`. Si hay más barberos activos que ese límite, se rechaza con 422 `LIMITE_BARBEROS_ACTIVOS` sin cambios parciales. No hay desactivaciones automáticas: el dueño decide a quién desactivar. **Motivo:** el límite efectivo de V2-DA-147 debe cumplirse también al bajar de plan y ante carreras con un alta. Hallazgo C-2.

## 3. Fallos y correcciones
| # | Origen | Fallo | Corrección | Commit | Pruebas |
|---|---|---|---|---|---|
| C-1 | Codex 195 | Una invitación emitida antes del vencimiento permitía unirse a un negocio con la suscripción vencida | V2-DA-172 | `ca3b394` | InvitacionSuscripcionIT **12/12** nuevas; InvitacionIT **41/41**, RegistroInvitadoIT **38/38**. Focal conjunto **250/250**; [evidencia](../pruebas/v2-cierre-196.md). |
| C-2 | Codex 195 | Bajar de plan (o una carrera alta/cambio) podía dejar más barberos activos que el cupo | V2-DA-173 | `b1dbcf3` | SuscripcionCupoIT **22/22** nuevas (incluidas **10 carreras**); CupoBarberosIT **22/22**, BarberoIT **84/84**; regresión billing **31/31**. Focal conjunto **250/250**; [evidencia](../pruebas/v2-cierre-196.md). |
| C-3 | Gemini g181 | El id de la ruta llegaba sin validar a `EjecutorEnNegocio`: un id fuera de `int4` daba 500 en lugar de 404. Además, `NOT_SUPPORTED` suspendería una transacción de un llamador futuro | Validación del rango antes de fijar RLS y `Propagation.NEVER`. Pruebas de 404, de inactivos y de otro negocio, y registro de invitado anónimo sin `BT_SESION` | `bb9e62e` | Focales **74/74** (SuscripcionCupoIT 31, InvitacionSuscripcionIT 12 y resto de billing). Copilot c022: aprobado |
| D-1…D-5 | Copilot c016 | README raíz, índice de `docs/v2`, backlog y `tareas.md` desactualizados respecto a lo publicado; cifra 896/898 | Redactado por Copilot (c021) y revisado por Claude | `e20572c` | — |
| D-6 | Copilot c016 | Las configuraciones de capturas y de sistema de diseño no entran en el E2E por defecto | Por diseño: son herramientas de evidencia visual, no pruebas de regresión funcional (`playwright.capturas.config.ts`, `playwright.ui-*.config.ts`) | — | — |

### 3.1 Correcciones de interfaz (hallazgos de Gemini g180a/b/c validados por Claude; commits `09a1f4c` y `3ce2339`)
Gemini revisó 123 capturas frescas (91 de recorridos y 32 de la parte comercial y la plataforma), con 0 desbordes y 0 infracciones de axe. El coordinador comprobó cada hallazgo en la captura y en el código. Solo se corrigió lo que un usuario real sufriría.

| # | Pantalla | Fallo | Corrección |
|---|---|---|---|
| U-1 | Reservar y Agenda del barbero (escritorio) | La campana de avisos tapaba el botón «Ayuda» (cliente y barbero) | La cabecera va en su propia fila para todos los papeles |
| U-2 | Agenda y Citas (celular) | La hoja de detalle subía sobre la cabecera y tapaba la campana y la cuenta | Su altura descuenta la cabecera |
| U-3 | Citas (escritorio) | La columna Precio se salía de la fila (celda con `display: block`) | Solo el texto de las tarjetas es bloque |
| U-4 | Primeros pasos e Inicio | «Comparta su página» figuraba como hecho sin servicios, barberos ni horarios; los horarios aparecían antes que los barberos | Orden servicios → barberos → horarios → compartir; el enlace solo figura como hecho cuando la página puede recibir reservas |
| U-5 | Confirmar reserva (celular) | El profesional quedaba fuera de la vista inicial | El profesional aparece en el resumen de la cita |
| U-6 | Textos | «máximo 72 bytes», «/n/{slug}», «operando con escrituras», «Ve las horas», «1 citas», fechas ISO en el historial, guion sin etiqueta en Barberos (celular), ayuda pegada al botón en el registro | Lenguaje llano en «usted», singular/plural, dd/MM/aaaa, etiquetas y espaciado |
| U-7 | Su plan y bandeja de WhatsApp | WhatsApp figuraba como función incluida sin salvedad | «WhatsApp (se activa por separado)» y aviso en la bandeja vacía. La tarjeta de vinculación del barbero ya está oculta en producción (`BARBERTURNO_WHATSAPP_PROCESADOR_HABILITADO=false`, V2-DA-109) |

**No se corrigieron** (registrados para después o para el responsable):
- Decisiones del responsable:
  - términos «borrador pendiente de revisión legal» y «Pronto publicaremos nuestros canales» (D-SAAS-2 y D-SAAS-4);
  - texto «Cómo pagar» provisional (D-SAAS-3);
  - columna Pro «Próximamente» (V2-DA-142).
- Preferencias de diseño:
  - dos botones negros en estados vacíos;
  - el botón «Ayuda» en su propia fila en el celular;
  - el menú de la web comercial en el celular;
  - el logotipo repetido.
- Mejoras que serían funciones nuevas:
  - estado vacío de Agenda sin barberos;
  - columna Estado en Clientes (escritorio);
  - acciones de invitación de la plataforma solo con una invitación pendiente;
  - «Su plan» en el menú lateral;
  - mensaje de «todo listo» en Primeros pasos.
- Artefactos de la captura:
  - barras fijas en las capturas de página completa;
  - imágenes diferidas de la galería comercial.
- Por diseño:
  - el menú lateral que no cabe en 900 px se desplaza por dentro (contenedor de Angular Material con `overflow: auto`);
  - los rótulos «Límite técnico» de Configuración (V2-07, el servidor fija esos rangos).

## 4. Pruebas del cierre
| Prueba | Resultado |
|---|---|
| Backend `mvnw verify` completo (JaCoCo y doclint), sobre C-1/C-2 | **4372/4372**, 0 fallos ni omisiones, BUILD SUCCESS (55:49 min) |
| Focales tras C-3 | **74/74** |
| Frontend: lint (con comprobadores de marca y de estilos), formato, unitarias y build | Correctos; unitarias **899/899** |
| E2E Playwright completo (Chromium y Firefox, 1440 y 360 px) con el jar definitivo | **136/136** (22,0 min) |
| Capturas del build definitivo (`capturar-ux.mjs`, 1440 × 900 y 390 × 844) | Ver [`pruebas/v2-cierre/`](pruebas/v2-cierre/README.md) |
| Revisiones independientes | Codex 195 · Copilot c016, c018, c019, c022 y c023 · Gemini g180a/b/c, g181 y g184 |

Jar definitivo: SHA-256 `e106effb68614bf4768368da2d987454dec33e17c7a458e6ba280c9a0c2b4ab0` (código de `4eb58ea`). **Sin migraciones nuevas.**

## 5. Publicación (02/12/2026)
| Paso | Resultado |
|---|---|
| Integración | Merge `c936eb7` en `main` (código idéntico a `4eb58ea`, el del jar), push y CI verde (frontend y backend) |
| Respaldo previo | Esquema, datos por negocio, base completa y datos completos de `barberturno_v2_demo`; ajustes de App Service; jar en servicio `app-antes.jar` = `CA6544D9…` (`a3258fc`). Antes del corte: Flyway 123, 0 barberías, 1 cuenta. Guardado fuera de Git (`.local/respaldo-cierre-20261201`) |
| Fase 1, con la app en marcha | Jar nuevo subido por partes a `/home/site/cierre` y verificado (`E106EFFB…`); jar anterior copiado y verificado; ensayo de reversión correcto |
| Fase 2, ventana | Parada 02:00:41 → copia con SHA-256 correcto 02:00:57 → arranque 02:01:00 → `UP` 02:04:42 (unos 4 min de corte). Sin migraciones |
| Verificación | 27 comprobaciones críticas correctas (salud, HTTPS, páginas, PWA con manifiesto nuevo, `assetlinks`, textos, registro de dueños cerrado, Google y correo no ofrecidos, 401/403/404, ingreso del administrador, 0 barberías). En el bundle servido están los textos del cierre (U-4, U-6, U-7) y el resumen con el profesional (U-5) |
| Cierre | Regla temporal del cortafuegos retirada. Sin prueba de humo con barberías temporales: la sustituye la prueba de aceptación del responsable (§6) |

**En producción:** `c936eb7`, jar SHA-256 `e106effb68614bf4768368da2d987454dec33e17c7a458e6ba280c9a0c2b4ab0`, Flyway 123, 0 barberías. **Reversión:** `revertir.ps1 -Modo aplicar` copia de vuelta el jar de `a3258fc`; no hay base que revertir.

## 6. Recorrido de aceptación del responsable
Se hace **en producción** con una barbería temporal, que se retira después: 0 barberías al terminar. Así se comprueba el sistema real (HTTPS, PWA, base y configuración de Azure) sin datos de personas ajenas. Se usan **tres cuentas ficticias**: `dueno.aceptacion@ejemplo.test`, `barbero.aceptacion@ejemplo.test` y `cliente.aceptacion@ejemplo.test`, con contraseñas que usted elija, porque la limpieza final (`tools/v2/limpiar-demo.sql`) se cancela si la barbería tiene cuentas con correos reales; no llega ningún correo porque no hay envío automático. La cuenta de plataforma es la de `BT_ADMIN_CORREO`/`BT_ADMIN_PASSWORD` (Azure Portal → App Service → Variables de entorno); no pegue nunca la contraseña en el chat. Entre papel y papel, use una ventana privada o cierre la sesión. Dirección: `https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net`.

| # | Papel y equipo | Paso | Resultado esperado |
|---|---|---|---|
| 1 | Plataforma · escritorio | Ingresar con la cuenta de administración de la plataforma → **Plataforma** → **Nueva barbería**: nombre «Prueba de aceptación», dirección web `prueba-aceptacion`, correo del propietario `dueno.aceptacion@ejemplo.test` | Se crea la barbería en estado Activo y se muestra **una vez** el enlace de invitación. No se envía correo, porque no hay SMTP: copie el enlace |
| 2 | Propietario · celular | Abrir el enlace → crear la cuenta (nombre, teléfono, contraseña, aceptar privacidad) | Entra a **Primeros pasos** de la barbería. Orden: servicios → barberos → horarios → compartir. «Comparta su página» figura **Pendiente** («Disponible cuando tenga servicios, barberos y horarios») |
| 3 | Propietario · celular | **Servicios** → Nuevo servicio (p. ej., «Corte», 30 min, S/ 25) y un segundo servicio | El diálogo guarda; el botón Guardar es visible en el celular |
| 4 | Propietario · escritorio | **Barberos** → Nuevo barbero con el correo del barbero `barbero.aceptacion@ejemplo.test`, teléfono de 9 dígitos, especialidad y contraseña temporal | Aparece activo. En el celular, la tarjeta muestra «Correo:» y «Teléfono:» |
| 5 | Propietario | **Horarios** → jornada de lunes a sábado para ese barbero | Primeros pasos queda con todo **Hecho** y el enlace público copiable |
| 6 | Propietario | **Configuración** → (opcional) WhatsApp público de 9 dígitos que empiece por 9 → Guardar | «Configuración guardada.» |
| 7 | Cliente · celular | Abrir `/n/prueba-aceptacion` → **Crear cuenta** con `cliente.aceptacion@ejemplo.test` → reservar: servicio → profesional «Sin preferencia» («Vea las horas de todos») → día y hora → **Confirmar** | En Confirmar, el resumen muestra fecha, hora, servicio, duración, precio y **profesional** antes del botón. La cita queda en **Mis citas** |
| 8 | Cliente · celular | En Mis citas: **Añadir a su calendario**, **Reprogramar** a otra hora y después **Cancelar** (con más anticipación que la configurada) | Cada acción se confirma; la cita cancelada pasa al historial |
| 9 | Cliente · escritorio | Reservar otra cita y quedarse en el paso 2 | La campana de avisos está **en su propia fila**: no tapa el botón **Ayuda** |
| 10 | Barbero · escritorio y celular | Ingresar con el correo del barbero y la contraseña temporal → cambiarla | Solo ve **su agenda**; la campana no tapa Ayuda. No hay tarjeta de WhatsApp (apagado en producción) |
| 11 | Propietario · celular | **Agenda** → abrir la cita del cliente → escribir una **nota para el equipo** | La hoja de la cita queda **debajo de la cabecera** (la campana y la cuenta se ven). La columna del barbero dice «1 cita» |
| 12 | Propietario · escritorio | **Citas** (tabla) y **Clientes** → ficha del cliente | La columna Precio queda alineada con su fila. El historial indica «Último año (dd/mm/aaaa a dd/mm/aaaa)» |
| 13 | Aislamiento | Con la sesión del cliente, abrir `/plataforma` y `/n/prueba-aceptacion/admin/servicios`; con la del barbero, `/n/prueba-aceptacion/admin/servicios` | Sin acceso (redirección o «no encontrado»), sin datos ajenos |
| 14 | Plataforma · escritorio | **Plataforma** → la barbería → **Suscripción** | Modalidad Piloto, sin cobro. No hace falta cambiar nada |
| 15 | Cierre | Avisar a Claude | Retira la barbería temporal y sus cuentas en una ventana breve (unos 4 min, con respaldo), y deja producción con 0 barberías |

Si algo no coincide, anote el número de paso, el equipo (celular o escritorio) y una captura.

Versión para seguir desde el celular, con casillas, notas por paso y botón para copiar el resultado: página privada https://claude.ai/artifact/6xSc2twsYYutsi75NjjMEv (puede compartirla si lo desea).

Retirada (la hace Claude cuando usted avise): respaldo nuevo de la base → aplicación detenida → `limpiar-aceptacion.ps1 -Modo ensayo` (termina en `ROLLBACK`) → `-Modo aplicar` → comprobación de que no quedan ni `prueba-aceptacion` ni las tres cuentas → arranque y verificación (0 barberías). Si algo falla, no se arranca hasta revisarlo y se puede restaurar el respaldo.

## 7. Datos para activar Elegant y Kusi en producción
La activación usa el mismo camino que los pasos 1 a 6 del recorrido. Las crea la plataforma, nacen en modalidad **Piloto**, plan Pro, sin vencimiento ni cobro (V2-DA-144/153), y cada propietario recibe su enlace por un canal que usted elija, porque no hay correo automático. **No se cargan los datos ficticios del piloto local.** Por cada barbería hacen falta:

| Dato | Formato y límites | Dónde se usa |
|---|---|---|
| Nombre comercial | Hasta 100 caracteres, como se mostrará al público | Alta en la plataforma y Configuración |
| Dirección web deseada | Minúsculas, números y guiones, hasta 40 (p. ej., `elegant`, `kusi`, `barberia-kusi`); no se puede cambiar después | `/n/{dirección}` |
| Correo del propietario | El de la persona titular que administrará la cuenta | Invitación del propietario |
| Encargado (si existe) | Correo; puede administrar casi todo salvo lo reservado al propietario | Invitación desde Equipo |
| Barberos | Por cada uno: nombre, correo, teléfono de 9 dígitos (opcional) y especialidad (obligatoria, hasta 100). Indicar si usará la aplicación (cuenta propia) | Barberos |
| Servicios | Por cada uno: nombre (2–80), descripción (hasta 300), duración en minutos (10–180) y precio en soles | Servicios |
| Horario semanal por barbero | Días y horas de inicio y fin (formato 24 h). Si hay refrigerio, dos tramos el mismo día | Horarios |
| Días sin atención conocidos | Feriados, vacaciones o permisos con fecha y barbero | Bloqueos |
| Reglas de reserva | Anticipación mínima para que el cliente cambie o cancele (min, por defecto 120); hasta cuántos días adelante se reserva (por defecto 30); máximo de citas activas por cliente (por defecto 3); si las reservas se confirman a mano; tolerancia de llegada (min) | Configuración |
| WhatsApp público (opcional) | 9 dígitos, empieza por 9; solo abre un chat, sin bot | Configuración |
| Autorizaciones | Consentimiento del propietario para publicar nombre, servicios y precios, y de cada barbero para mostrar su nombre (Ley 29733). Deben confirmar que los datos son reales y vigentes | Requisito previo |

Esta versión no muestra la dirección física ni el logotipo de la barbería; si los envían, se guardan para una versión posterior. El registro de clientes queda abierto en la página de cada barbería; el alta pública de dueños sigue cerrada (D-SAAS-6).

La página privada del §6 incluye la plantilla única de Elegant y Kusi (pestaña «Piloto»): se rellena en el navegador y el botón «Copiar plantilla» genera el texto para pegar en el chat; nada se envía ni se guarda fuera del navegador.

### Precauciones para la carga (auditoría 198 de Codex)
- Cree cada barbería desde **Plataforma**: nace en modalidad Piloto, plan Pro y sin vencimiento. No inicie una prueba desde la suscripción.
- El límite inicial es de 10 barberos activos aunque el plan permita 15: si hacen falta más, el propietario sube el límite en Configuración.
- Duraciones de 10 a 180 minutos en múltiplos de 10; las jornadas de un mismo día no pueden solaparse y se interpretan en hora de Lima.
- Teléfonos de 9 dígitos, sin `+51` ni espacios; el WhatsApp público además debe empezar por 9.
- Nombres de barberos y de servicios sin dobles espacios ni espacios al inicio o al final (las tildes, la ñ y los apóstrofos sí se admiten).
- El enlace de invitación del propietario caduca a los 7 días y se muestra una sola vez: si caduca o se pierde, renuévelo desde Plataforma.
- Si el propietario ya tiene cuenta en BarberIA (por ejemplo, como cliente de otra barbería), debe ingresar con ella y aceptar la invitación; «Crear cuenta» le diría que el correo ya existe.
- Si un barbero ya tiene cuenta en BarberIA: envíele una invitación desde Equipo y, cuando la acepte, cree su perfil en Barberos → Nuevo barbero → «Persona que ya está en el equipo» (V2-UX5, [doc 38](38-v2-ux5-vincular-barbero.md); disponible cuando se publique esa versión).
- Cargue servicios, barberos y horarios antes de compartir el enlace público.

## 8. Pendientes del responsable
- Hacer el recorrido de §6 y avisar para retirar la barbería temporal.
- Enviar los datos y las autorizaciones de §7, y decidir quién entrega los enlaces de invitación a los propietarios.
- Ya registrados: D-SAAS-2 (dominio y canales de contacto: la web muestra «Pronto publicaremos nuestros canales»), D-SAAS-3 (cobro y comprobantes: el texto «Cómo pagar» es provisional), D-SAAS-4 (términos y privacidad definitivos: hoy un borrador marcado como tal), D-SAAS-5 (retención), D-SAAS-6 (apertura del registro de dueños), SMTP, Google OAuth, WhatsApp en producción, INDECOPI, libro de reclamaciones virtual, copia externa de la clave de distribución Android y APK probada en un teléfono.

### Pendientes técnicos (sin módulos nuevos)
- **Resuelto en V2-UX5 (14/12/2026, [doc 38](38-v2-ux5-vincular-barbero.md); sin publicar):** vincular como barbero una cuenta ya existente exigía su identificador interno (`usuarioId`): faltaba la selección de miembros en el diálogo y el texto decía «administrador» (auditoría 198, hallazgo 5).
- `tools/v2/limpiar-demo.sql` (herramienta general) sigue tomando como candidatas todas las cuentas `@ejemplo.test` salvo el administrador y conserva cuentas con fichas de recuperación, identidades externas o auditoría global (auditoría 198, hallazgos 1 y 2). Para la aceptación, el envoltorio `limpiar-aceptacion.ps1` (corregido el 02/12/2026 y revisado por Copilot) solo continúa si las cuentas ficticias distintas del administrador son las tres de la aceptación y no hay otros administradores de plataforma, aborta si `psql` falla (hallazgo 3) y, al aplicar, comprueba que ya no existen el negocio ni las tres cuentas.
- Exportación de Graphify: el exportador escribe enlaces con otra capitalización; queda resuelto por el normalizador local, pero conviene avisarlo aguas arriba si se actualiza Graphify.

## 9. Documentación y mapas
- Este documento y las evidencias: `docs/v2/35-cierre-primera-version.md`, `docs/pruebas/v2-cierre-196.md` y `docs/v2/pruebas/v2-cierre/`.
- Obsidian, sincronizado con `c936eb7`: `D:\Obsidian\Proyectos\BarberTurno\Notas\`. Las ocho notas del cierre, con el prefijo «BarberIA - », son Inicio, Arquitectura, Módulos, Flujos, Permisos, Despliegue, Pruebas y Pendientes. Se empieza por `BarberIA - Inicio`. Cada nota distingue lo implementado y publicado, lo implementado pero no activo en producción y lo propuesto. Las notas manuales no tienen enlaces rotos. Las carpetas `Resumen\` y `_grafo\` se generan con Graphify. Los 351 enlaces de `_grafo\` apuntaban a archivos existentes con otra capitalización (el exportador de Graphify deduplica los nombres sin distinguir mayúsculas pero escribía el enlace con la capitalización del nodo). Solución reproducible (02/12/2026, encargo 197 de Codex, revisado por Copilot): `D:\Herramientas\graphify\normalizar-enlaces.ps1` se ejecuta dentro de `actualizar-mapa.ps1` tras `graphify export obsidian` y antes de copiar a la bóveda, reescribe los enlaces con la capitalización exacta y aborta si alguno es ambiguo o no tiene destino; `comprobar-enlaces.ps1` lo verifica y `-ForzarExportacion` repite la exportación sin reconstruir el grafo. Resultado: 418 enlaces corregidos en la regeneración, **0 enlaces rotos** en `Notas`, `Resumen` y `_grafo`, idempotente.
- Graphify, regenerado desde cero sobre `c936eb7` (14 237 nodos exportados y 610 comunidades): `D:\Proyectos\BarberTurno\graphify-out\` (`GRAPH_REPORT.md`, `graph.json` y `graph.html`). Se consulta desde la raíz con `mapa "pregunta"`, `mapa -Explicar Clase` o `mapa -Camino A B`.

## 10. Qué hizo cada agente
| Agente | Implementó | Revisó |
|---|---|---|
| **Codex** | C-1 y C-2 (`b1dbcf3`, `ca3b394`) con 34 pruebas nuevas y focales 250/250; se quedó sin cuota antes del `verify` | Auditoría 195 de permisos, aislamiento e integridad: 2 fallos medios |
| **Gemini** | Notas de Obsidian Flujos, Permisos y Pruebas (g182, g183) | Recorridos visuales g180a/b/c (123 capturas, 53 hallazgos), diff de C-1/C-2 (g181), correcciones de interfaz (g184, g185), notas de Copilot (`_revision-g182`) |
| **Copilot** | Notas de Obsidian Inicio, Arquitectura, Módulos, Despliegue y Pendientes (c017, c020); documentación del repositorio (c021) | Código y documentación (c016), C-1/C-2 (c018), interfaz (c019), C-3 (c022), U-5 (c023), notas de Gemini (`_revision-c020`) |
| **OpenCode** (incorporado el 02/12/2026, modelo gratuito) | Actualización de las notas de Obsidian al estado publicado (o001) | — |
| **Claude** | Decisiones V2-DA-172/173, C-3, U-1…U-7, documento 35, `verify`/E2E/capturas, integración, respaldo, despliegue, verificación, Graphify y copia a Obsidian. También hizo la comprobación técnica de las notas que iba a hacer Codex | Validación de cada hallazgo antes de corregirlo; revisión de la documentación de Copilot |

Nadie aprobó su propio trabajo. Lo que escribió Codex lo revisaron Copilot y Gemini; lo que escribió Claude, Copilot (código) y Gemini (capturas); las notas de Gemini, Copilot; y las de Copilot, Gemini.
