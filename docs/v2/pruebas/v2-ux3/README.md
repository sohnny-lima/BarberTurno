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
| Frontend: unitarias, lint (tokens y marca), formato y _build_ | **896/896** en la ejecución final del coordinador, todo en verde; bundle inicial 521 kB |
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

## 6. Publicación (01/12/2026)

| Dato | Valor |
| --- | --- |
| Commit desplegado | merge `056f456` en `main`; CI de GitHub en verde (backend y frontend) |
| Artefacto | jar de `7342bba` (mismo código de producción que `056f456`), SHA-256 `52f31e34e7d58a93…`, 144 863 432 B: el mismo que pasó el E2E 136/136 |
| Respaldo previo | `.local/respaldo-ux3-20261130/` (fuera de Git): Flyway 122, **0 barberías y 1 cuenta**, volcados completo, de esquema y de datos, ajustes, `ngsw.json` y `app-antes.jar` (= `8cd4478`, SHA-256 `195580cd…`) |
| Preparación (aplicación en marcha) | Jar subido en 6 partes de 25 MB a `/home/site/ux3`, unido y comprobado con SHA-256. El jar anterior se copió allí y también se verificó. Ensayo de reversión sin cambios. |
| Ventana | parada 01:16:20, copia con `cp` y hash del destino correcto, arranque 01:16:39, **UP 01:20:04** (hora de Lima). Flyway 122 → **123**. |
| Prueba de humo | Dos barberías temporales `humo-*` por la API real: alta, catálogo, reserva y aislamiento (403/404). UX3: WhatsApp solo en su barbería, número inválido 400, nota visible en la cita, el cliente no la recibe y no puede escribirla (403), y la nota de A es inaccesible desde B (404/403/404). |
| Limpieza | Con la aplicación detenida (01:24:03–01:27:55) se retiraron las dos barberías de humo (ensayo con ROLLBACK y después COMMIT). Estado final: **0 barberías, 1 cuenta (administrador), Flyway 123**. Regla temporal del cortafuegos retirada. |
| Verificación (`verificar-barberia.ps1`) | Pasan salud, HTTPS, páginas, PWA (manifiesto 1796076275214 → 1796101875654), `assetlinks`, textos de marca, UX y UX2, registro cerrado (catálogo y API 409), Google y correo no ofrecidos, 401/403/404, ingreso del administrador y 0 barberías. **Falla una comprobación estática más estricta que el requisito:** «Organiza tu agenda» sigue en el bundle. Está en la constante `texto` de `core/marca/marca.ts`, que ya no se usa en pantalla, y en la meta descripción de `index.html`, que se ve en la vista previa al compartir un enlace. Lo visible de `/para-barberias` ya está en «usted» (ver capturas). Queda como observación para el siguiente bloque. |
| Capturas de producción | [`produccion/`](produccion/): `/para-barberias` en «usted» con el aviso de alta cerrada en Zinc, y la plataforma con la ayuda abierta (celular y escritorio) |

**Reversión** (`.local/respaldo-ux3-20261130/revertir.ps1 -Modo aplicar`):

1. Detener la aplicación.
2. Ejecutar `tools/v2/revertir-v123.sql` con el rol de migraciones. Quita las columnas nuevas y la fila 123 de Flyway; solo se pierden el WhatsApp público y las notas escritas después del despliegue.
3. Copiar con `cp` el `app-antes.jar` que ya está verificado en el servidor y comprobar su SHA-256.
4. Arrancar y esperar la salud.

Si hiciera falta restaurar la base entera, `base-completa-antes-ux3.dump` es de las 01:05 del 01/12/2026.

Las dos observaciones que quedaban (meta descripción y constante de marca en tuteo; eslogan distinto en `/para-barberias`) se cerraron y publicaron el mismo día: ver §7.

### Aclaración de la cifra de pruebas unitarias

El informe del encargo 193 registra **898/898** en la ejecución completa de unitarias realizada durante ese encargo, antes de las correcciones de g179/194. En esas correcciones, dos comprobaciones que leían archivos se trasladaron de Vitest al lint; por eso la ejecución final del coordinador, posterior a ese cambio, registra **896/896** unitarias. Tras g179 también se ejecutó el conjunto focal de las dos specs afectadas: **8/8**. Las cifras corresponden a ejecuciones y alcances distintos; no son resultados contradictorios.

## 7. Cierre de textos y metadatos (01/12/2026)

Decisión del responsable: **«Tu barbería, en orden.» en todas partes** (V2-DA-171).

| Dato | Valor |
| --- | --- |
| Cambios | El antetítulo de `/para-barberias` sale de `MARCA.eslogan` («Tu barbería, en orden.»). `MARCA.texto` y `og:description` pasan a «Organice su agenda, administre su equipo y permita que sus clientes reserven en línea.». `tools/comprobar-marca.mjs` (lint) exige que `og:description` sea idéntico a `MARCA.texto` y rechaza los textos retirados en la marca y la web comercial. |
| Implementación | Codex, encargos 193 (`dcd07bf`, `44a27fc`) y 194 (`50dab60`, correcciones de la revisión). Merge `a3258fc` en `main`. Evidencia: [`../../../pruebas/v2-ux3-193.md`](../../../pruebas/v2-ux3-193.md). |
| Revisión | Gemini g179 (diff): sin defectos; 3 riesgos bajos en las pruebas nuevas (rutas desde `cwd()`, tipos de Node en todas las specs, guarda de «usted» que quitaba el eslogan sin acotarlo), validados y corregidos por Codex en el 194. Copilot c015 (22 capturas y los tres archivos): aprobado. |
| Pruebas | Unitarias **896/896** en la ejecución final del coordinador, lint (con la guarda nueva, que falla ante el texto antiguo) y formato; _build_ sin avisos; E2E completo **136/136** (23,9 min) con el jar desplegado; 90 capturas locales, 0 desbordes y 0 infracciones axe. |
| Respaldo | `.local/respaldo-ux3b-20261201/` (fuera de Git): Flyway 123, 0 barberías, 1 cuenta; volcados completo, de esquema y de datos; ajustes; `ngsw.json`; `app-antes.jar` = jar de UX3 (`52f31e34…`). |
| Despliegue | Preparación con la aplicación en marcha en `/home/site/ux3b` (jar `ca6544d9…`, 144 863 440 B, verificado) y ensayo de reversión. Ventana: parada 06:00:28, `cp` y hash correctos, arranque 06:00:47, **UP 06:04:22**. Sin migraciones: Flyway sigue en 123. |
| Verificación | `verificar-barberia.ps1`: **todas las comprobaciones críticas pasan**, incluidas «versión UX3 servida» y las dos nuevas (metadatos en «usted» y eslogan único). 0 barberías. Regla temporal del cortafuegos retirada. |
| Capturas de producción | [`produccion-cierre/`](produccion-cierre/) |

**Reversión:** `.local/respaldo-ux3b-20261201/revertir.ps1 -Modo aplicar` detiene la aplicación, copia el `app-antes.jar` verificado en el servidor, comprueba su SHA-256 y arranca. No hay base que revertir.
