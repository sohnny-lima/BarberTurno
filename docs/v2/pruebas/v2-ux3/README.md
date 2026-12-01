# Evidencias · V2-UX3: WhatsApp público, nota del cliente y ayuda por pantalla (01/12/2026)

> Especificación: [`../../34-v2-ux3-contacto-notas-ayuda.md`](../../34-v2-ux3-contacto-notas-ayuda.md) (V2-DA-165…170). Informes de implementación: [`../../../pruebas/v2-ux3-191.md`](../../../pruebas/v2-ux3-191.md) y [`../../../pruebas/v2-ux3-192.md`](../../../pruebas/v2-ux3-192.md), que incluye la tabla literal de textos de ayuda.

## 1. Qué incluye

| Función | Comportamiento |
| --- | --- |
| **WhatsApp público** | El propietario escribe en Configuración un número de 9 dígitos que empiece por 9; puede dejarlo vacío. Si hay número y la barbería está activa, su página de reservas y cada cita de Mis citas muestran «Escribir por WhatsApp». El botón abre `wa.me` con un mensaje que la persona envía; no hay ningún envío automático. |
| **Nota para el equipo** | Es una preferencia por cliente y por barbería, de hasta 500 caracteres, con el aviso «Solo la ve el equipo de {barbería}…». Propietario y encargado la escriben desde la ficha. El barbero asignado la lee y la escribe desde la cita de su agenda. El cliente no la recibe nunca. Si la barbería está suspendida, la nota queda en solo lectura. La anonimización la borra y oculta el editor. |
| **Ayuda breve** | Un botón «Ayuda» en la cabecera de cada pantalla abre un panel en línea con 2 a 4 indicaciones según el rol: 24 pantallas y 32 variantes. Solo describe funciones disponibles; una prueba falla si aparecen Google, correo, cobros, caja, comisiones, IA o «próximamente». Escape cierra el panel y devuelve el foco al botón. |
| **Detalles visuales pendientes** | `/para-barberias` usa «usted» en todo el texto. El aviso informativo pasa a Zinc, sin azul (contraste 18,1:1). Además, el icono queda alineado y separado del texto en los botones «Ayuda» y «Escribir por WhatsApp». |

Fuera de este bloque: caja, comisiones y las demás propuestas del documento 33 §4.

## 2. Aislamiento y permisos (backend, `ContactoNotasIT` y `ContactoNotasMigracionIT`)

- La cuenta de una barbería B recibe **404** sobre la ficha o la cita de A: lo garantizan RLS por `negocio_id` y los filtros explícitos.
- El barbero no asignado recibe 404. El cliente no puede escribir la nota y nunca la recibe, ni en `ReservaDto` ni en otras respuestas.
- Un número de formato inválido devuelve 400 y una nota de 501 caracteres, también 400. Encargado y barbero reciben 403 al intentar cambiar el WhatsApp.
- El público solo ve el número si la barbería está ACTIVA.
- La migración V123 añade las columnas con `GRANT` por columna al rol de la aplicación. `tools/v2/revertir-v123.sql` la deshace.

## 3. Revisión

| Paso | Resultado |
| --- | --- |
| Codex 191 (funciones 1 y 2) | Implementación completa. Se quedó sin cuota antes de hacer los commits; el coordinador hizo `473523d` y `1fbffc7`. |
| Gemini g176 (diff de 191) | Aislamiento, permisos, migración y concurrencia correctos. Encontró 4 problemas menores (aviso de nota guardada tras cambiar de cita, editor visible en fichas anonimizadas, confirmación inalcanzable en Reservar, validación del enlace); Codex los corrigió en 192. |
| Codex 192 (ayuda y detalles) | Implementación completa, E2E 136/136. Se quedó sin cuota antes del informe; el coordinador lo cerró en `a492ec1`. |
| Coordinador | Revisó cada texto de ayuda contra la pantalla. En las capturas encontró el icono pegado, Mis citas vacía de noche y el WhatsApp entre los datos que cambia la plataforma; los corrigió en `d4e9981` y `782d184`. |
| Gemini g177b (diff de 192) | 4 hallazgos válidos: «Ver Mis citas» para quien no tiene ficha, la frase de Inicio oculta en celular, la invitación del visitante y Escape global. El coordinador los corrigió en `7342bba`. |
| Gemini g178 (correcciones del coordinador) | Las cuatro resuelven sus hallazgos sin regresiones. Quedaron 2 observaciones menores de pruebas, corregidas en `d8231e1`. |

## 4. Pruebas

| Comprobación | Resultado |
| --- | --- |
| Backend `verify` completo (473523d/1fbffc7) | **4336/4336**, BUILD SUCCESS, Javadoc sin avisos, JaCoCo correcto |
| Backend tras las correcciones de 192 (`Cliente`, DTO) | `verify` ampliado **2656/2656**, cobertura por paquete ≥ 88 % |
| Frontend: unitarias, lint (tokens y marca), formato y _build_ | **896/896**, todo en verde; bundle inicial 521 kB |
| E2E (Chromium y Firefox, 1440 y 360 px) | **136/136** (21,6 min) con el jar desplegado. Incluye contacto y nota de extremo a extremo, más la ayuda del dueño y del cliente (apertura, ARIA, 44 px, axe y Escape con foco). |
| Capturas (`capturar-ux.mjs`, 1440 × 900 y 390 × 844) | ver §5 |

## 5. Capturas

En [`despues/`](despues/), con datos ficticios del piloto local, nunca de producción:

- `70`: página pública con el botón.
- `71`: Mis citas con el botón.
- `72`: Configuración con el número.
- `73`: ficha con nota.
- `74`: cita de la agenda con nota.
- `76`, `78`, `79`: ayuda abierta en Inicio, Agenda, Clientes, Configuración, Reservar y Mis citas.
- `80`: `/para-barberias`.
- El resto son las pantallas ya existentes, para comprobar que no hay regresiones.

Resultado: **90 capturas, 0 con desborde horizontal y 0 infracciones axe**, a 1440 × 900 y 390 × 844. El paso previo prueba que el botón «Guardar» del diálogo «Nuevo servicio» queda visible en las dos medidas. En local el registro de dueños está abierto (perfil `dev`), así que `/para-barberias` muestra «Empezar prueba gratis»; en producción sigue cerrado.

El script de capturas ahora avanza de día si hoy no quedan horas, espera la tarjeta de la cita antes de la 71 y a que la ficha se abra antes de la 73. Así se repite igual a cualquier hora.

## 6. Publicación

PUBLICACION
