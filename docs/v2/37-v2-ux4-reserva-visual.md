# V2-UX4 · Reserva con foto del profesional y transiciones (13/12/2026)

> Encargo del responsable (13/12/2026): tomar ideas de una referencia en vídeo (reserva de una barbería en el celular, con entrada desde WhatsApp) y aplicarlas a BarberIA: transiciones, elección del barbero con su foto y aspecto moderno, usando las skills de Emil Kowalski y **conservando el diseño actual** (Zinc + Figtree, doc 27).
> **Estado:** integrado en `main` (`70f8a1b`) y publicado en Azure el 13/12/2026, con autorización del responsable.

## 8. Despliegue (13/12/2026)

- **Paquete:** SHA-256 `d6412ab04f76b9b55276df0be1ef3fc9ac3d36bf1ef10a037716658d084a8203`, construido de `70f8a1b` en una copia limpia.
- **Respaldo previo:** esquema, datos, base completa, ajustes y paquete anterior (`e106effb…`) en `.local/respaldo-ux4-20261213/`.
- **Preparación:** con la aplicación en marcha se subió el paquete nuevo y se comprobó su SHA-256 en el servidor.
- **Corte (hora de Lima):** parada 14:58:30, arranque 14:58:52 y salud `UP` 15:04:34 (6 min), con 0 barberías en producción.
- **Comprobado en producción:** 28 comprobaciones correctas (27 críticas y una informativa); Flyway 124 sin fallos; `barbero_foto` con RLS forzada y la aplicación sin más permisos que los previstos. **No** se ha subido ninguna foto en producción: no hay barberías.
- **Vuelta atrás:** `revertir.ps1 -Modo aplicar` (ensayado sin aplicar): detiene la aplicación, ejecuta `tools/v2/revertir-v124.sql` y repone el paquete anterior. Borra las fotos subidas.

## 1. Qué se toma de la referencia

| Idea de la referencia | En BarberIA | Motivo |
| --- | --- | --- |
| Barbero a pantalla con foto grande y nombre enorme | **Sí**: panel del profesional en el paso 1 | Es lo más reconocible y ayuda a elegir |
| Selector numerado 1–5 | **No**: se conservan las opciones con nombre y miniatura | Un número no dice quién es; el nombre es accesible |
| Telón de color con «¡Vamos con Mateo!» | **Sí**, en negro Zinc y solo para el cliente | Se ve una vez por reserva; tapa la espera de las horas |
| Telón «¡Cita agendada!» | **Sí**, al confirmar | Momento poco frecuente que merece celebrarse |
| Tarjeta oscura de resumen con foto, nombre y hora | **Sí**, en «Confirmar» | Se comprueba de un vistazo con quién y a qué hora |
| Naranja, cursiva pesada y fondo con líneas | **No** | Se conserva la identidad del doc 27 |
| Pantalla de carga con el logotipo | **No** | Retrasa a quien viene a reservar |
| Horas ocupadas tachadas | **No** | El servidor solo devuelve horas libres; mostrar las ocupadas expondría la agenda |
| Entrada y confirmación por WhatsApp | **Diseñado, no implementado** (§6) | Depende del WhatsApp de producción, aún sin contratar |

## 2. Decisiones

- **V2-DA-179 · Foto del profesional.** Una foto opcional por perfil y barbería, guardada en PostgreSQL (tabla `barbero_foto`), no en un almacenamiento externo. **Motivo:** sin coste ni servicio nuevo, entra en el respaldo existente y hereda RLS. Con ≤ 10 profesionales por barbería y ≤ 300 KB por foto el volumen es irrelevante. Levanta la exclusión «fotos de profesionales» del doc 01 §5.
- **V2-DA-180 · El servidor rehace la imagen.** Solo se acepta JPEG y el servidor lo decodifica y lo vuelve a codificar. **Motivo:** elimina los metadatos (ubicación incluida), descarta archivos que no son imágenes y limita el tamaño final. Las dimensiones se leen de la cabecera antes de decodificar, y las fotos se tratan de una en una, para acotar la memoria que puede pedir una imagen maliciosa.
- **V2-DA-181 · URL con versión.** `BarberoDto.foto` lleva una versión (hash corto) y la imagen se guarda una hora en la caché del navegador; después se revalida con `ETag` (304 si no cambió). Cambiar la foto cambia la URL. **Motivo:** en el celular no se vuelve a descargar, y si el profesional retira su permiso la foto deja de verse pronto (una caché pública de un año, la primera idea, no se puede retirar; hallazgo de la revisión g192).
- **V2-DA-182 · Sin foto también se ve bien.** El panel muestra las iniciales en grande sobre el mismo fondo. Ninguna barbería está obligada a subir fotos.
- **V2-DA-183 · Movimiento con criterio.** Curvas y duraciones en roles de `tailwind.css` (`--curva-*`, `--duracion-*`). Los telones son solo para el cliente y no bloquean: no capturan toques y la acción ya está en marcha debajo. La reserva asistida no los lleva, porque el personal la usa muchas veces al día. Con «reducir movimiento» no hay telones ni desplazamientos.
- **V2-DA-184 · Botón «Reservar en la web» en WhatsApp (13/12/2026, aprobado por el responsable).** Al pulsar [Reservar] se envía la lista de servicios y, después, un mensaje `cta_url` con un botón que abre `/n/{slug}/reservar`. Va aparte porque Meta no admite mezclar un botón de enlace con botones de respuesta, y va después para que el menú numerado de Twilio siga vigente. No se repite al cambiar de página ni al repetir el paso. El origen sale de `barberturno.whatsapp.conversacion.url-web` (`BT_URL_PUBLICA`), nunca de la petición: si está vacío o no es un origen HTTPS puro (sin ruta, consulta ni fragmento), el botón no se envía. En Twilio Sandbox, que no tiene este botón, sale el texto con la dirección.

## 3. Foto: modelo y contrato

Migración aditiva `V124__foto_barbero.sql`:
- `barbero.foto_version varchar(16)` anulable, `CHECK (foto_version ~ '^[0-9a-f]{16}$')`.
- `barbero_foto (negocio_id, barbero_id, contenido bytea, actualizado_en)`, PK `(negocio_id, barbero_id)`, FK compuesta a `barbero(negocio_id, id)` con `ON DELETE CASCADE`, `CHECK (octet_length(contenido) BETWEEN 1 AND 307200)`, RLS forzada como V118 y permisos mínimos para el rol de la aplicación.

| Petición | Quién | Respuesta |
| --- | --- | --- |
| `GET /api/barberos` | Público | Cada `BarberoDto` añade `foto`: versión de 16 hexadecimales; se omite si no hay |
| `GET /api/barberos/{id}/foto` | Público | 200 `image/jpeg`; 404 si no existe, no tiene foto, es de otra barbería, la barbería está suspendida o el perfil está inactivo (salvo ADMIN de esa barbería). `?v=` igual a la versión vigente → `Cache-Control: max-age=3600, private`; sin `v` o con otra → `no-cache`. Perfil inactivo → `no-store` |
| `PUT /api/barberos/{id}/foto` | ADMIN + CSRF | Cuerpo `image/jpeg` de hasta 2 MB. 200 con el `BarberoDto` actualizado; 400 `VALIDACION` si no es un JPEG legible o mide menos de 320 × 400 o más de 2400 por lado |
| `DELETE /api/barberos/{id}/foto` | ADMIN + CSRF | 200 con el `BarberoDto` sin foto; repetirlo no falla |

El resultado guardado es un JPEG RGB de proporción 4:5, recortado al centro, de 720 × 900 como máximo y sin metadatos. Todas las rutas existen bajo `/api/n/{slug}/…`, como el resto.

## 4. Pantallas

1. **Reservar, paso 1.** Panel del profesional (foto o iniciales, nombre y especialidad) sobre las opciones. «Sin preferencia» muestra al equipo. Las opciones llevan miniatura y siguen siendo botones de opción con su nombre.
2. **Reservar, paso 2.** La selección recordada lleva la miniatura.
3. **Reservar, paso 3.** Resumen oscuro con foto, nombre y hora.
4. **Barberos (gestión).** Miniatura en la lista; en «Editar barbero», subir, cambiar y quitar la foto. El navegador la recorta y reduce antes de enviarla. Aviso: «Suba la foto solo con el permiso del profesional. Se verá en la página pública de reservas.»

## 5. Guion del movimiento

| Momento | Elemento | Movimiento | Duración |
| --- | --- | --- | --- |
| Elegir profesional | Foto entrante y saliente (a la vez) | Opacidad y 12 px en la dirección de la lista; transición interrumpible | 260 ms |
| Elegir profesional | Nombre | Opacidad y 8 px, 40 ms después | 260 ms |
| Elegir servicio, profesional, día u hora | La propia opción | `scale(0.97)` al pulsar | 140 ms |
| Cambiar de paso | Contenido del paso | Desplazamiento de Material en la dirección del avance | 260 ms |
| Pasar a la fecha (cliente, con profesional elegido) | Telón «¡Vamos con {nombre}!» | Sube, se mantiene y sale por arriba | 900 ms en total |
| Reserva creada (cliente) | Telón «¡Cita reservada!» con el visto que se dibuja | Igual, sobre el cambio de pantalla | 1 300 ms en total |

**No se mueven:** la lista de horas (se consulta y cambia muchas veces), el texto de ayuda, los precios ni nada de la agenda del personal.

## 6. WhatsApp: cómo lo hace la referencia y qué falta aquí

El vídeo usa tres piezas de la plataforma de WhatsApp Business:
1. **Mensaje con botón de enlace** (`interactive` de tipo `cta_url`): la persona escribe, el negocio responde «Elija su barbero» con el botón «Agendar cita», que abre la web dentro de WhatsApp.
2. **La web de reservas**, la misma que ya tiene BarberIA.
3. **Mensaje de confirmación** con un botón de respuesta («Confirmado»), enviado por el servidor al crearse la reserva.

Lo que BarberIA ya tiene: recepción firmada de mensajes, cola de salida, ventana de 24 horas, plantillas, menú guiado con botones y bandeja (V2-08…V2-11), probados con simulador y Twilio Sandbox. Lo que falta:

| Pieza | Trabajo | Depende de |
| --- | --- | --- |
| Botón «Reservar en la web» | **Hecho** (V2-DA-184), probado solo con el simulador | Nada |
| Confirmación automática al reservar en la web | Medio: unir la ficha web con su WhatsApp y pedir consentimiento | Número verificado del cliente |
| Botón «Confirmo mi asistencia» | Medio: regla nueva sobre el estado de la cita | Decisión de negocio |
| Usarlo con clientes reales | — | Cuenta de WhatsApp Business del responsable (P2-05), plantillas aprobadas y coste por mensaje |

Mientras tanto sigue disponible «Escribir por WhatsApp» (V2-DA-165), que abre la conversación con el mensaje ya escrito y no tiene coste.

## 7. Verificación (13/12/2026)

| Comprobación | Resultado |
| --- | --- |
| Backend (`mvnw verify`, código final) | 4434 pruebas, 0 fallos; cobertura y Javadoc sin avisos. Incluye permisos, CSRF ausente e incorrecto en `PUT` y `DELETE`, aislamiento, barbería suspendida, cambios simultáneos, migración V123→V124 con reversión repetida y exportación/restauración con foto |
| Interfaz | 917 pruebas unitarias, 0 fallos; lint correcto; paquete inicial de 524,77 kB (aviso en 540) |
| E2E | Batería completa en Chromium a 1440 px (36/36) y 360 px (36/36). El flujo nuevo pasa también en Firefox a 1440 y 360 px, con axe sin infracciones. En una tanda falló una prueba de Citas al vaciar la base entre proyectos, antes de abrir la página; al repetirla pasó |
| Revisión independiente (Gemini) | g192, código: 10 hallazgos, todos corregidos. Los más importantes: la foto se veía en una barbería suspendida y la caché pública de un año impedía retirarla. g193 y g194: correcciones confirmadas y 2 defectos visuales en celular, corregidos |
| Revisión independiente (Codex) | 202: permisos, RLS, reversión de V124, foto y caché sin fallos; 2 fallos en el botón de WhatsApp (espera del menú en Twilio y validación del origen), corregidos. 203: «publicable» |
| WhatsApp | El botón se ha probado solo con el simulador. En producción la entrada y la salida de WhatsApp siguen deshabilitadas |
| Fotos reales y celular físico | **Sin probar.** Las pruebas usan una ilustración; falta verlo con fotos de verdad y en un teléfono |

**Estado:** en la rama `tarea/V2-UX4-reserva-visual`; sin integrar en `main` ni publicar. Para publicar hay que aplicar V124 con el procedimiento de dos fases; la vuelta atrás usa `tools/v2/revertir-v124.sql`, que borra las fotos subidas.
