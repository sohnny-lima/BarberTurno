# V2-UX3 · Contacto por WhatsApp, notas del cliente y ayuda por pantalla (30/11/2026)

> Encargo del responsable (30/11/2026): implementar, revisar, integrar y desplegar el bloque 1–3 de las propuestas de `33-mejoras-ux-referencia.md` §4, con los dos detalles visuales pendientes de V2-UX2. Se usan las skills de diseño y accesibilidad (Impeccable y UI/UX Pro Max). La identidad no cambia: Zinc + Figtree, títulos rectos, botones en píldora, tarjetas sin sombra, sin cursivas ni acentos azules. Se prueban permisos, aislamiento, celular y escritorio. El paquete se prepara y verifica antes de iniciar el despliegue, con respaldo y procedimiento de reversión. Caja, comisiones y las demás funciones quedan fuera. No se contrata ningún servicio.

## 1. Alcance

| # | Función | Qué incluye | Qué no incluye |
| --- | --- | --- | --- |
| 1 | WhatsApp público de la barbería | Número opcional que configura el propietario; botón «Escribir por WhatsApp» que abre `https://wa.me/51…` con un texto inicial que la persona puede cambiar antes de enviarlo | Envío automático, recordatorios, bandeja, verificación del número, WhatsApp Business API |
| 2 | Nota del cliente para el equipo | Una nota de texto por ficha de cliente (por barbería), visible y editable solo por el equipo autorizado de esa barbería | Historial de versiones, adjuntos, etiquetas, datos de salud, visibilidad para el cliente |
| 3 | Ayuda por pantalla | Panel breve y plegable con 2–4 indicaciones de lo que se puede hacer en esa pantalla | Asistente, chat, IA, tutoriales en vídeo, funciones no disponibles |
| 4 | Detalles visuales de V2-UX2 | `/para-barberias` con trato de «usted»; `aviso-info` sin azul | Cambios de identidad |

## 2. Decisiones

- **V2-DA-165 (30/11/2026) · WhatsApp público por barbería.** Columna `negocio.whatsapp_publico varchar(9)` anulable con `CHECK (whatsapp_publico ~ '^9[0-9]{8}$')` (celular peruano, sin prefijo). Solo lo edita el **propietario** desde Configuración (`ConfiguracionNegocioDto.whatsappPublico`, anulable; cadena vacía → nulo). Se expone en `NegocioPublicoDto.whatsappPublico` solo si el negocio está ACTIVO. El enlace se construye en el cliente como `https://wa.me/51<número>?text=<texto codificado>` y se abre en otra pestaña (`rel="noopener noreferrer"`). **Motivo:** la persona contacta a la barbería sin que BarberIA envíe mensajes ni dependa de WhatsApp en producción. El texto de ayuda del campo avisa que el número será público.
- **V2-DA-166 (30/11/2026) · Dónde aparece el botón.** En la página pública `/n/{slug}` (cabecera de la barbería), en el estado «Reservas en línea no disponibles», en la tarjeta de la cita recién creada en Mis citas y en cada cita de «Mis citas» de esa barbería (texto con el código `BT-…`). Si no hay número, el botón no aparece y no queda hueco. Texto inicial: «Hola, {barbería}. » o «Hola, {barbería}. Le escribo por mi cita BT-{id} del {fecha} a las {hora}.» (fecha y hora de Lima). Aclarado en el encargo 192: el store navega a Mis citas al confirmar; no existe una confirmación intermedia visible.
- **V2-DA-167 (30/11/2026) · Nota del cliente.** Columnas en `cliente`: `nota_equipo varchar(500)`, `nota_actualizada_en timestamptz`, `nota_actualizada_por bigint REFERENCES usuario(id)` (anulables). La ficha ya está aislada por `negocio_id` con RLS, así que la nota de un cliente en Elegant y la de la misma persona en Kusi son independientes y nunca se cruzan. **Leen y editan:** propietario y encargado (ficha del cliente, `PUT /api/clientes/{id}/nota`) y el barbero **solo** para clientes de reservas que tiene asignadas (detalle de la cita en la agenda, `PUT /api/reservas/{id}/nota-cliente`). **No la ven:** el cliente (nunca viaja en sus respuestas), otro barbero sin reserva asignada con esa persona (404), ninguna cuenta de otra barbería (404). Texto vacío borra la nota. Un negocio suspendido solo permite leerla (`NEGOCIO_SUSPENDIDO`). La anonimización de la ficha la borra. La exportación y la restauración del negocio la incluyen (son genéricas por columnas). **Motivo:** preferencias de servicio útiles para atender, con mínimo privilegio y aislamiento por barbería.
- **V2-DA-168 (30/11/2026) · Privacidad de la nota.** El campo muestra siempre «Solo la ve el equipo de {barbería}. Anote preferencias de servicio; no registre datos de salud ni otros datos sensibles.» No se registra su contenido en los logs ni en la auditoría (solo el hecho de la edición, si ya existe un evento equivalente). El cliente puede solicitar sus datos a la barbería como con el resto de su ficha.
- **V2-DA-169 (30/11/2026) · Ayuda por pantalla.** Componente compartido `bt-ayuda` (botón de texto «Ayuda» con icono, `aria-expanded`/`aria-controls`, panel en línea bajo la cabecera, cierra con Escape y devuelve el foco), textos centralizados en un catálogo por pantalla y rol. Cada texto describe **solo** funciones disponibles para ese rol en esa pantalla: no menciona Google, correo, cobros, WhatsApp en producción, caja ni nada pendiente. Sin estado persistente. **Motivo:** enseñar la tarea en su sitio sin asistente ni IA.
- **V2-DA-170 (30/11/2026) · Detalles visuales.** `/para-barberias` pasa a «usted» en todo el texto de marca. `aviso-info` usa superficie y borde Zinc con su icono, sin tono azul, manteniendo el contraste AA y el `role="status"`.
- **V2-DA-171 (01/12/2026) · Eslogan y metadatos.** «Tu barbería, en orden.» se usa igual en toda la aplicación y la web comercial, por decisión del responsable; es una frase de marca fija y no se adapta a «usted». El eslogan sale de `MARCA.eslogan`; `MARCA.texto` y `og:description` comparten «Organice su agenda, administre su equipo y permita que sus clientes reserven en línea.», en «usted», como el resto del texto comercial (V2-DA-170). **Motivo:** cerrar las observaciones de la verificación de producción de V2-UX3.

## 3. Migración

`V123__contacto_y_nota_cliente.sql` (aditiva, sin reescribir datos):
- `ALTER TABLE negocio ADD COLUMN whatsapp_publico varchar(9)` con su restricción nombrada `negocio_whatsapp_publico_formato`.
- `ALTER TABLE cliente ADD COLUMN nota_equipo varchar(500), ADD COLUMN nota_actualizada_en timestamptz, ADD COLUMN nota_actualizada_por bigint` con FK nombrada `cliente_nota_actualizada_por_fk` (`ON DELETE SET NULL`).
- `GRANT UPDATE` de las columnas nuevas al rol de la aplicación, como V112 y V116.

**Reversión** (solo con la aplicación detenida y antes de volver al jar anterior): `tools/v2/revertir-v123.sql` elimina las columnas y la fila 123 de `flyway_schema_history`. Se prueba en la base de migración local antes del despliegue.

### 3.1 Contratos de las funciones 1 y 2 (encargo 191)

Se conservan los prefijos canónicos `/api/n/{slug}/…` y el ámbito RLS existente;
las rutas siguientes se expresan sin el prefijo, como en los contratos v2 previos.

| Operación | Solicitud y respuesta | Autorización |
| --- | --- | --- |
| `GET /api/configuracion` | `ConfiguracionNegocioDto` añade `whatsappPublico: string \| null` | Propietario |
| `PUT /api/configuracion` | Conserva los campos existentes y admite `whatsappPublico`, nueve dígitos que comienzan por 9; vacío/blanco se normaliza a nulo. Devuelve la configuración guardada. | Propietario; sesión y CSRF |
| `GET /api/negocio` | `NegocioPublicoDto` añade `whatsappPublico: string \| null` | Público, exclusivamente negocio ACTIVO; suspendido/inexistente → 404 |
| `PUT /api/clientes/{id}/nota` | `{texto: string \| null}` de hasta 500 caracteres; devuelve la ficha `ClienteDto` actualizada | Propietario y encargado; `{id}` es ficha local |
| `PUT /api/reservas/{id}/nota-cliente` | Misma entrada; devuelve la ficha `ClienteDto` actualizada | Propietario, encargado o barbero asignado a esa cita |

En ambas escrituras de nota: sesión y CSRF obligatorios; CLIENTE → 403;
recurso ajeno/inexistente en el ámbito o cita no asignada al barbero → 404;
negocio suspendido → 409 `NEGOCIO_SUSPENDIDO`; texto excesivo → 400 `VALIDACION`;
ficha anonimizada → 409 `CONFLICTO`. Texto nulo o blanco retira la nota.

La ficha de gestión y `ReservaDto.cliente` añaden `notaEquipo` (texto opcional),
`notaActualizadaEn` (instante ISO-8601 opcional de la última edición o retirada)
y `puedeAnotar` (booleano del servidor). Las tres propiedades se omiten con
`NON_NULL` cuando el actor no está autorizado; también en el alta propia de ficha.
El editor se presenta cuando llega `puedeAnotar`, sin inferir permisos de roles en
el frontend. La suspensión conserva la lectura y el aviso de solo lectura existente.
Se incluye únicamente la fecha de edición; no se expone el nombre del autor.
La exportación/restauración descubre las columnas y la nueva FK a usuario de forma
genérica, sin cambiar su contrato. No se registra el contenido de la nota.

## 4. Pruebas exigidas

- **Backend (IT con PostgreSQL):** propietario guarda y borra el WhatsApp; formato inválido → 400; encargado y barbero → 403; el público lo recibe solo si el negocio está ACTIVO. Nota: propietario y encargado leen/escriben; barbero asignado lee (en `ReservaDto`) y escribe; barbero no asignado → 404; cliente nunca la recibe (ni en `ReservaDto` ni en otras respuestas); cuenta de Kusi sobre una ficha de Elegant → 404 (RLS); negocio suspendido → `NEGOCIO_SUSPENDIDO`; anonimización la borra; 501 caracteres → 400.
- **Frontend (unitarias):** enlace `wa.me` correcto y ausente sin número; formulario de Configuración; nota en ficha y agenda con su aviso de privacidad; `bt-ayuda` accesible (teclado, Escape, foco) y sin textos de funciones no disponibles.
- **E2E:** recorrido del propietario que configura el número y del cliente que ve el botón; nota escrita por el propietario y leída por el barbero asignado.
- **Capturas** (`capturar-ux.mjs`, 1440 × 900 y 390 × 844, axe y desborde): Configuración con el número, página pública con el botón, Mis citas con el botón, ficha con nota, cita de la agenda con nota, ayuda desplegada en varias pantallas, `/para-barberias`.

## 5. Despliegue

Paquete preparado y verificado **antes** de detener nada: jar construido del commit integrado y probado en E2E, SHA-256 anotado, subido en partes a `/home/site/` y comprobado en el servidor mientras la aplicación sigue en marcha. Respaldo previo (volcados, ajustes, `app-antes.jar`). Ventana: detener, copiar con `cp`, comprobar el hash del destino, arrancar (Flyway 122 → 123), verificar. Reversión documentada en `docs/v2/pruebas/v2-ux3/README.md`.
