# Evidencias · V2-SAAS (plataforma comercial)

> 29/11/2026 · Rama `tarea/V2-SAAS-plataforma` (worktree `BarberTurno-saas`). Contrato: [`../../29-saas-comercial.md`](../../29-saas-comercial.md). **Sin push, sin merge a `main`, sin Azure, sin contrataciones.** Todos los datos son ficticios (`@ejemplo.test`, nombres con «(ficticio)»).

## 1. Qué se entregó
| Bloque | Implementó | Revisó | Resultado |
|---|---|---|---|
| S0 especificación, índices, marca en título/PWA/TWA | Claude | Codex (en 175–177) | doc 29, V2-DA-139…154 |
| S1 suscripciones, planes, permisos en el servidor, alta del dueño | Copilot c020 (cortado por cuota mensual) + Claude | Codex 175, Gemini g168, Codex 177 | migración V121, paquete `billing`, filtro de suscripción, cupo efectivo de barberos, WhatsApp solo con Pro |
| S1 pruebas negativas | Gemini g171 | Claude (ejecución) | CSRF ×12, papel ×3, plataforma y gracia |
| S2 web de ventas, alta (pantalla), términos, marca central | Gemini g166 | Codex 176 | `/para-barberias`, `/registro-negocio`, `/terminos`, `MARCA`, `comprobar-marca.mjs` |
| S3 piloto Elegant y Kusi | Gemini g167 + g170 | Codex 176 | perfil `piloto`, `DatosPilotoIT`, `PilotoAislamientoIT` |
| S5 «Su plan», aviso, Primeros pasos, plataforma | Copilot c021 | Gemini g169, Codex 177 | `/n/{slug}/plan`, `/n/{slug}/primeros-pasos`, panel de suscripción |
| Integración | Claude | Codex 177 | rutas, armazón, marca en pantallas y en el servidor |

## 2. Pruebas
| Batería | Resultado |
|---|---|
| Backend `verify` completo (rama integrada, con JaCoCo y Javadoc `doclint`) | **4286 pruebas, 0 fallos, BUILD SUCCESS** (antes de los últimos ajustes de marca y E2E; los cambios posteriores del servidor solo tocan textos y una constante, con su prueba unitaria en verde) |
| Pruebas nuevas de billing + inventarios + plataforma + cupo + suspensión | 214/214 |
| Piloto: `DatosPilotoIT` + `PilotoAislamientoIT` | 13/13 |
| Frontend unitarias / lint (incl. estilos y marca) / build | 831/831 · OK · OK |
| E2E (Chromium y Firefox, 1440 y 360 px) | **124/124** (incluye `v2-saas-comercial`: web de ventas, precios reales, 390 px y alta de un dueño hasta Primeros pasos) |

### 2.1 E2E y capturas
- Suite completa: **124/124** en 16,6 min (Chromium y Firefox; 1440 y 360 px). Durante la integración aparecieron y se corrigieron: el vaciado de la base de pruebas (el `TRUNCATE … CASCADE` borraba la suscripción del negocio 1; el SQL con tildes fallaba en `psql -c` de Windows), las páginas comerciales sin región `main` al salir del armazón (defecto real de accesibilidad) y dos pruebas con el nombre antiguo o un selector ambiguo.
- Capturas reales: **32** en [`capturas/`](capturas/) (web de ventas, alta, términos, reserva pública de Elegant y Kusi, panel de cada propietario, persona compartida, cliente compartido, «Su plan», Primeros pasos y suscripciones en la plataforma), sin desborde horizontal (`capturas/resumen.json`). Las capturas de la sección «Conozca el sistema por dentro» de la web de ventas son de la ronda anterior y aún muestran «BarberTurno» (SAAS-P8).

### 2.2 Aislamiento comprobado (piloto)
`PilotoAislamientoIT`, con sesiones reales y CSRF válido, en **ambos sentidos** (Elegant↔Kusi) y para propietario, encargado, barbero y cliente:
- lecturas por la ruta del otro negocio (reservas, una reserva por id, Citas con búsqueda, Clientes y ficha, servicios con inactivos, equipo, reporte y Excel) → 403/404 sin datos ajenos en el cuerpo;
- escrituras (crear y cancelar reservas, editar servicio, invitar, cambiar rol, revocar, editar ficha) por la ruta ajena **y por la propia con ids ajenos** → 403/404 y huella SQL intacta;
- **contenido**: el equipo, el resumen de reportes y el `.xlsx` (abierto con Apache POI) de cada negocio solo contienen sus datos;
- persona compartida «Valeria (ficticia)»: encargada en Elegant (gestiona) y barbera en Kusi (solo su agenda, 403 en gestión); cliente compartido «Diego (ficticio)»: en cada negocio solo sus reservas de ese negocio.

### 2.3 Suscripción y permisos del plan (servidor)
- Estados `PILOTO`, `EN_PRUEBA`, `ACTIVA`, `EN_GRACIA` (3 días) y `VENCIDA` con sus bordes exactos (`SuscripcionEstadoTest`).
- Vencida: escrituras del personal y reserva nueva del cliente → 409 `SUSCRIPCION_VENCIDA`; lecturas, Excel, cancelar reserva y salir del equipo → permitidos; un pago lo reactiva (`SuscripcionVencidaIT`, `SuscripcionPlataformaIT`).
- Plus limita a 5 barberos activos aunque el negocio admita 10; el canal de WhatsApp exige Pro (`FUNCION_NO_INCLUIDA`).
- Alta del dueño: cuenta + negocio + propietario + prueba de 7 días exactos con el `Clock`; una prueba por cuenta también con dos altas simultáneas y con índice único; registro cerrado fuera de `dev`/`test` (`RegistroNegocioIT`, `RegistroCerradoIT`).
- Los negocios existentes y los de la plataforma nacen `PILOTO`: **ninguno empieza a descontar días** (disparador de V121).

## 2.4 Fase 2 (30/11/2026): limitador de registro y exportación/restauración
- Limitador (doc 30 §1): Gemini g172 cortado por cuota y completado por Claude; Codex 178 y 179-B1 (claves antes del global; un rechazo por IP gastaba cupo global) corregidos. `LimitadorRegistroTest` 6, `LimitadorRegistroFilterTest` 3, `LimitadorRegistroIT` 6.
- Exportación/restauración (doc 30 §2): Gemini g173b + g174; Codex 179 (6 hallazgos), 180 (2) y 181 (1) corregidos. `ExportacionNegocioIT` 6, `RestauracionNegocioIT` 8 (Elegant vuelve a la misma huella, **huella de Kusi y huella global idénticas**, fallo a mitad con reversión total y secuencias intactas, archivo incompleto, versión, cuentas, slug, negocio borrado), `PerfilRestauracionIT` 1.
- Rama integrada: `verify` **4316/0** (JaCoCo y Javadoc), E2E **124/124**.

## 3. Versión navegable local
`D:\Proyectos\BarberTurno-saas\.local\navegar-v2-saas.ps1` (no versionado): arranca el jar con los perfiles `dev,piloto` sobre la base desechable `barberturno_v2_test`, pide la clave de las cuentas ficticias y abre `http://localhost:8081/para-barberias`. Cuentas: `propietario.elegant@`, `encargado.elegant@`, `barbero1.elegant@`, `cliente1.elegant@` (y las mismas con `.kusi`), `valeria.compartida@`, `diego.compartido@` y `plataforma-local@` (todas `@ejemplo.test`). `-Capturar` regenera las capturas de `capturas/`.

## 4. Revisión cruzada (resumen)
- **Codex 175 (S1):** 6 hallazgos (histórico de pagos modificable, pruebas CSRF, Javadoc, inventario de tablas, limitador de intentos, redondeo); sin exposición cruzada. Corregidos salvo el limitador → **SAAS-P9** (no existía en `/api/registro`; el registro está cerrado hasta D-SAAS-6).
- **Gemini g168 (S1):** N+1 en el listado, índice único, pruebas de plataforma y gracia, Javadoc → corregidos.
- **Codex 176:** S3 aserciones débiles → reforzadas (g170); S2 rutas sin conectar y comprobador débil → corregidos en la integración.
- **Gemini g169 (S5):** 5 hallazgos de fechas de gracia, formulario de pago acoplado, reintento del aviso, textos duplicados → corregidos.
- **Codex 177 (código de Claude):** 2 hallazgos (rama de gracia, aviso de mensualidad) → corregidos.

## 5. Límites honestos
- Nada probado con dinero real, pasarela, correo real ni Google real. Cobro manual registrado por la plataforma.
- El plan Pro no se vende (V2-DA-142/154): sus diferencias reales hoy son solo más barberos.
- TotalBarber: solo se observó la parte pública; su panel privado sigue sin observar (D-5).
