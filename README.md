# BarberIA

**BarberIA** · Plataforma de reservas y gestión para barberías. *Tu barbería, en orden.* Más citas. Menos desorden: organice su agenda, administre su equipo y permita que sus clientes reserven en línea.

> **Estado al 13/12/2026:** la versión multibarbería V2 de BarberIA está integrada en `main` y publicada en Azure; producción ejecuta `70f8a1b` (desde el 13/12/2026), con Flyway 124, registro de dueños cerrado y 0 barberías. WhatsApp está disponible solo en Sandbox; la IA, el correo SMTP y Google no están configurados para producción. El cierre de esta primera versión se documenta en [`docs/v2/35-cierre-primera-version.md`](docs/v2/35-cierre-primera-version.md); el monitoreo y el mantenimiento programados de producción, en [`docs/v2/36-monitoreo-mantenimiento.md`](docs/v2/36-monitoreo-mantenimiento.md); la reserva con fotos de los profesionales, en [`docs/v2/37-v2-ux4-reserva-visual.md`](docs/v2/37-v2-ux4-reserva-visual.md). La marca comercial definitiva rige desde el 30/11/2026; el repositorio, el paquete Java `pe.barberturno`, las bases, los roles y el paquete Android `pe.barberturno.app` conservan su nombre técnico original (V2-DA-151). Detalle de la plataforma comercial en [`docs/v2/29-saas-comercial.md`](docs/v2/29-saas-comercial.md).

La conciliación mensual de disponibilidad se ejecuta con `pwsh -NoProfile -File tools/v2/operacion/disponibilidad-mensual.ps1` (mes anterior en Lima; `-Mes yyyy-MM` para otro mes cerrado). Requiere sesión de Azure CLI en lectura y guarda el informe fuera del repositorio. Regresión sin red: `pwsh -NoProfile -File tools/v2/operacion/probar-disponibilidad.ps1`. Procedimiento, ventanas y límites en [el plan de operación](docs/v2/36-monitoreo-mantenimiento.md#6-procedimientos); resultado de noviembre en [la evidencia](docs/v2/pruebas/v2-proy/README.md#8-disponibilidad-de-noviembre). La tarea mensual está preparada; su instalación queda al coordinador.

## Origen académico (BarberTurno v1)

Sistema web de reservas y turnos para una barbería de una sede en Huamanga, Perú. Proyecto académico de Integrador I: Sistemas Software (UTP). Arquitectura A1: Angular 22, Spring Boot 4.1.1 / Java 21 y PostgreSQL 18; toda la lógica de negocio reside en Java. Los datos de demostración son ficticios.

El repositorio y las bases locales están preparados (T-01). El backend ya arranca, ejecuta sus pruebas y ofrece health y Swagger en desarrollo (T-02). El frontend permite registrarse, ingresar, cambiar la contraseña, editar el perfil y salir, con Material, navegación por rol y protección XSRF (T-12). El ADMIN también gestiona servicios y barberos, con altas, edición, estados y contraseña temporal (T-17).

## Desarrollo local de la versión multibarbería

La V2 multibarbería está publicada desde `main`. Esta sección conserva instrucciones para levantar el sistema localmente; no describe un despliegue pendiente. Las operaciones de negocio usan `/api/n/{slug}/…`. La gestión de plataforma y los estados multinegocio están implementados. El arnés E2E usa exclusivamente la base de pruebas de v2.

El responsable prepara el entorno una sola vez desde la raíz con `tools/preparar-entorno-v2.ps1` (PostgreSQL 18.6, puerto 5433). El script crea exclusivamente las bases `barberturno_v2`, `barberturno_v2_test` y `barberturno_v2_migracion`, propiedad de `barberturno_v2`, y el rol operativo `barberturno_v2_app`, sin privilegios administrativos ni propiedad. No reutilice bases o credenciales de v1. En este equipo ya está preparado.

Los perfiles `dev` y `test` importan automáticamente `.local/barberturno.env` del worktree. Las claves son `BT_DB_USER`/`BT_DB_PASSWORD` para la aplicación y `BT_FLYWAY_USER`/`BT_FLYWAY_PASSWORD` para migraciones; las variables del proceso prevalecen. No imprima el archivo ni lo versione. Consulte la plantilla sin secretos `tools/barberturno-v2.env.example`.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot'
cd backend
.\mvnw.cmd verify
# Tras terminar las pruebas, para desarrollo:
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=dev
```

`dev` usa `http://localhost:8081` y `barberturno_v2`; `test`, `barberturno_v2_test`. Flyway aplica V1 y las migraciones V100+ con el propietario y Hibernate valida con el rol operativo. Las pruebas de instalación y actualización limpian únicamente `barberturno_v2_migracion`, comprobando su nombre antes de hacerlo. Ejecute siempre una sola suite o aplicación contra PostgreSQL a la vez. La suite conserva el negocio único al limpiar los datos de prueba.

Las rutas de negocio exigen `/api/n/{slug}/…`; las antiguas, incluido `/api/auth/registro`, devuelven 404 antes de los controladores. Cualquier propiedad `barberturno.tenancy.alias-legado.*` impide arrancar en todos los perfiles: elimínela de la configuración local. El registro de clientes se inicia desde la página de su barbería (`/registro?returnUrl=/n/{slug}/reservar`) y usa `/api/n/{slug}/registro`; el de personal usa el enlace de invitación, sin crear una ficha de cliente. Las rutas globales de identidad no reciben contexto de negocio. Cada transacción fija RLS localmente y lo pierde al terminar; no cambie de negocio dentro de una transacción. `barberturno.tenancy.negocio-inicial-slug` y `barberturno.demo.negocio-slug` delimitan los inicializadores mediante un slug explícito; si no existe, fallan sin elegir otro. Evidencia y criterios: [V2-05](docs/v2/pruebas/v2-05.md).

Para uso real, deje `barberturno.tenancy.negocio-inicial-slug` vacío (variable de entorno `BARBERTURNO_TENANCY_NEGOCIOINICIALSLUG`): el inicializador crea o acredita solo la cuenta `ADMIN_PLATAFORMA` de `BT_ADMIN_*`, sin negocio ni membresía. Conserva las credenciales y bajas existentes. En `prod` el slug es opcional y `BT_ADMIN_*` siguen siendo obligatorios. Con un slug explícito se mantiene la propiedad inicial y se exige que el negocio exista; `dev` y `test` conservan `barberturno`. La limpieza excepcional de datos demo, tras respaldo y con la aplicación detenida, se documenta en [V2-REAL](docs/pruebas/v2-real-164.md); los scripts están en `tools/v2/limpiar-demo.sql` y `tools/v2/limpiar-demo.psql`.

Frontend v2: active Node 24.21.0 con fnm (estrategia `recursive`, instrucciones abajo), ejecute `cd frontend`, `npm ci` y `npm start`. El proxy de este worktree apunta a **8081**; entre por `http://localhost:4200`. `/negocios` muestra sus relaciones, con entrada directa cuando solo hay una; `/n/barberturno/reservar` y `/n/sur/reservar` permiten consultar sin sesión. Las rutas antiguas llevan al selector o al ingreso, sin barbería implícita. El bloque de barbería permite cambiar de negocio y elegir personal/cliente si la cuenta tiene ambos papeles. El papel cliente queda en la URL (`?papel=cliente`) y se envía al servidor mediante la cabecera aprobada; las rutas globales no la llevan.

Calidad del frontend: `npm run lint`, `npm run format:check`, `npm test -- --watch=false` y `npm run build`. Para E2E, desde `frontend/` y con fnm activo, instale una vez los navegadores en la caché del worktree y ejecute:

```powershell
$env:PLAYWRIGHT_BROWSERS_PATH = Join-Path $PWD 'tmp/navegadores'
npx playwright install chromium firefox
npm run e2e
```

El arnés de esta rama usa exclusivamente **`barberturno_v2_test`** y rechaza cualquier otro `BT_E2E_DB`. Exige las credenciales del rol operativo y del propietario para Flyway/limpieza; genera claves demo, administrador y JWT aleatorios solo en el proceso. Arranca el jar `dev,demo` en **8081**, con reloj fijo 28/09/2026 09:00 Lima, sin Angular aparte. Ejecuta los proyectos Chromium/Firefox a 360/1440 px con un worker; limpia antes y después de cada proyecto, restaura el negocio inicial y conserva Flyway. Comprueba puertos y otras sesiones; **nunca a la vez que Maven, otro E2E o la aplicación**. El informe está en `frontend/tmp/e2e/informe/index.html`; las capturas de .1, en `docs/pruebas/v2-07/capturas/v2-07-1/`. Los comandos y capturas históricos de v1 de más abajo no se ejecutan en esta rama. Termine backend y Angular antes de ejecutar Maven.

Con `dev,demo` y `BT_DEMO_PASSWORD` configurada en el entorno del proceso, el arranque carga también el escenario multinegocio idempotente. Desde `backend/`, después de terminar cualquier suite: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev,demo"`. Sin esa contraseña se omite la carga; los reinicios conservan claves, configuración y bajas existentes. La barbería inicial es `barberturno` (30 días, confirmación automática); `sur` tiene 14 días y confirmación manual. Ambas tienen catálogo y jornadas para reservar.

| Cuenta ficticia (todas usan BT_DEMO_PASSWORD al crearse) | Papeles de la demo v2 |
|---|---|
| `plataforma@ejemplo.test` | ADMIN_PLATAFORMA, sin membresías |
| `multirol@ejemplo.test` | Propietario en barberturno; barbero en sur |
| `personal-cliente@ejemplo.test` | Barbero y cliente en barberturno |
| `encargado@ejemplo.test` | Encargado en barberturno; propietario en sur para mantenerla operativa |
| `cliente@ejemplo.test` | Cliente en las dos barberías; se conserva la cuenta de la demo académica |

Para actuar como cliente, envíe `X-BT-Papel: CLIENTE` solo en `/api/n/{slug}/…`. Una ficha activa concede el papel CLIENTE y elimina los permisos de personal de esa petición; sin ficha no hay papel local. Otro valor o la cabecera fuera del prefijo da 400 `VALIDACION`. Sigue siendo obligatorio CSRF al escribir. `GET /api/n/{slug}/sesion` refleja el papel efectivo; `GET /api/mis-negocios` publica todos los `papeles` disponibles; `GET /api/n/{slug}/negocio` expone los seis parámetros públicos aprobados (suspendido → 404). [Contrato y pruebas de V2-07.0](docs/v2/pruebas/v2-07.md).

## Twilio Sandbox local (V2-TW)

Adaptador de pruebas en la rama `tarea/V2-TWILIO-sandbox`; contrato y recorrido manual en
[20-v2-twilio-sandbox.md](docs/v2/20-v2-twilio-sandbox.md). Meta conserva su transporte habitual sin
el perfil `twilio`. `prod,twilio` impide arrancar y, sin `twilio`, los dos callbacks nuevos dan 404.

Para la prueba manual, el responsable prepara la base separada **`barberturno_v2_twilio`**, configura
`BT_DB_URL` para ella y carga únicamente en el proceso las credenciales locales y las variables
`BT_TWILIO_ACCOUNT_SID`, `BT_TWILIO_AUTH_TOKEN`, `BT_TWILIO_NUMERO` y `BT_TWILIO_URL_PUBLICA`
([plantilla sin valores nuevos](tools/barberturno-v2.env.example)). `BT_TWILIO_URL_PUBLICA` debe ser
la base HTTPS pública exacta, sin barra final. Desde `backend/`, con JDK 21 y sin otras suites activas:
`.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev,demo,twilio"`. La demo requiere
`BT_DEMO_PASSWORD`. Este encargo no prepara esa base ni arranca la aplicación ni abre un túnel.

El arranque registra idempotentemente los canales de `barberturno.whatsapp.twilio.canales` después de
la demo: `+14155238886` en `barberturno` y el número ficticio `+15005550006` en `sur`. Ambos negocios
deben estar preparados (la demo multinegocio los crea). La lista vacía conserva el par histórico
`numero`/`negocio-slug`; para cambiar el Sandbox con `BT_TWILIO_NUMERO`, vacíe la lista o ajuste sus pares.
Números o slugs duplicados impiden arrancar. No sustituye un canal diferente.
Sin credenciales o URL pública no se reclama la outbox y los callbacks dan 401.
Los menús son texto numerado: su correspondencia caduca a las 24 h o al reiniciar; escriba «menú»
para recuperarla. Por defecto, el webhook recoge hasta cinco respuestas por TwiML, con hasta 10 s
para la primera, 1,5 s de silencio entre mensajes y un tope total de 12 s. Admite remitentes BSUID
sin teléfono mediante una identidad sintética estable. Menús, esperas y respuestas retenidas se
separan por número y persona. Una opción fuera de rango repite inmediatamente el menú actual;
`menu`, `hola`, `inicio` y `0` vuelven al inicio, también tras la derivación a una persona.
Sin espera abierta, un destino sintético retiene hasta cinco respuestas durante diez minutos,
delante de las del siguiente webhook; si la persona no vuelve, caducan y se eliminan sin enviarse.
Un teléfono E.164 conserva REST, con al menos 3 s entre solicitudes y el emisor de su negocio.
`barberturno.whatsapp.twilio.respuesta-twiml=false` conserva REST para teléfonos y la traducción
anterior de números fuera de rango; los sintéticos se retienen por V2-DA-108.
Las plantillas y los textos de más de 1600 caracteres fallan permanentemente
sin llamar al proveedor.

En Agenda, el profesional con perfil y membresía activos puede generar un código desde la tarjeta
«WhatsApp de la barbería» y enviarlo al número de ese negocio como `vincular XXXX-XXXX`. Caduca en
diez minutos, es de un uso y permite `agenda hoy`, `agenda mañana` y `desvincular`, también con Meta.
Cada consulta revalida el acceso. Las escrituras web conservan sesión y CSRF. El código se transforma
en SHA-256 antes de persistir incluso el evento de entrada; no se muestra el WhatsApp en la web.

Las verificaciones automatizadas usan el ejecutor serializado de este equipo, sin Twilio real:

```powershell
pwsh -File D:\Proyectos\BarberTurno-v2\.local\mvn-v2-test.ps1 -Worktree D:\Proyectos\BarberTurno-v2-twilio -Registro target\v2-twilio.log '-Dtest=*Twilio*' test
```

Ejecuciones y límites: [adaptador inicial](docs/v2/pruebas/v2-tw.md) y [BSUID/TwiML](docs/v2/pruebas/v2-tw-157.md).

## Entorno

El empaquetado de producción de T-33 genera un único jar con Angular: active Java 21 y Node 24.21.0 con fnm, y ejecute `cd backend` y `mvnw.cmd clean verify -Pcon-frontend` (Linux: `./mvnw clean verify -Pcon-frontend`). El build normal no ejecuta npm. Consulte [la guía de despliegue](docs/despliegue.md) para variables obligatorias de `prod`, base endurecida, proxy TLS, CSP, servicio y monitor de health. Proveedor/TLS (P-03), PostgreSQL local actualizado (T-38) y respaldo/recuperación (T-36) siguen pendientes.

| Herramienta | Requisito |
|---|---|
| Java | JDK 21; instalación de referencia: `C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot` |
| Backend | Spring Boot 4.1.1 y Maven Wrapper; no requiere instalar Maven |
| Frontend | Angular 22 y Node 24.21.0 con fnm; versión fijada en `.node-version` (DA-18) |
| Base de datos | PostgreSQL 18 en `localhost:5433`; el PostgreSQL 17 de `:5432` no se usa |
| Control de versiones | Git, rama principal `main` |

No se requiere Docker para las pruebas locales. La zona horaria del negocio es `America/Lima`. PostgreSQL local es 18.6 (actualizado en T-38, DA-16).

## Preparar PostgreSQL local

Desde la raíz del proyecto, con PostgreSQL 18 iniciado:

```powershell
psql -X -h localhost -p 5433 -U postgres -d postgres -f tools/db-local.sql
```

Si `psql` no está en el PATH, o apunta al cliente 17, use el ejecutable 18:

```powershell
& 'C:\Program Files\PostgreSQL\18\bin\psql.exe' -X -h localhost -p 5433 -U postgres -d postgres -f tools/db-local.sql
```

Introduzca la contraseña de `postgres` cuando se solicite. Al crear el rol `barberturno` (o si ya existe sin contraseña), el script solicita dos veces una contraseña de desarrollo para ese rol mediante `\password`, sin mostrarla. Consérvela fuera del repositorio y úsela posteriormente como `BT_DB_PASSWORD`.

En la preparación de este equipo se generó una contraseña aleatoria y se conservó únicamente en `.local/barberturno.env`, ignorado por Git. Ese archivo contiene `BT_DB_PASSWORD` y el backend lo importa automáticamente solo con los perfiles `dev` y `test`, según DA-17. No comparta su contenido.

El script crea únicamente lo que falta: el rol de aplicación sin privilegios administrativos y las bases `barberturno` y `barberturno_test`, ambas propiedad de ese rol. Puede ejecutarlo dos veces para comprobar la idempotencia. Conserva los datos y las contraseñas existentes; si una base ya tiene otro dueño o el rol tiene permisos incompatibles, se detiene para su revisión. No crea tablas: las migraciones Flyway corresponden a T-06.

Para automatizar la autenticación administrativa, puede usar un archivo local `.local/pgpass.conf` (ignorado por Git) y definir `$env:PGPASSFILE` con su ruta absoluta. El formato de una entrada es `localhost:5433:postgres:postgres:<contraseña local>`. Restrinja el acceso al archivo a su usuario; no comparta ni versione su contenido.

## Configuración de la aplicación

Los perfiles `dev` y `test` importan las rutas opcionales `../.local/barberturno.env[.properties]` y `./.local/barberturno.env[.properties]`. Así el archivo se carga al ejecutar Maven desde `backend/` o el jar desde la raíz del repositorio. Use formato `CLAVE=valor`, sin `export` ni comillas. Las variables de entorno prevalecen sobre el archivo. `prod` exige las ocho variables de la tabla y no importa secretos locales; tampoco debe combinarse con `dev`, `test` o `demo`. La convención anterior `backend/.env.local` queda sustituida por DA-17.

La [plantilla de variables](tools/barberturno.env.example) separa desarrollo/pruebas de producción y contiene únicamente marcadores y datos ficticios. Las claves exclusivas de producción están comentadas: no las active en `.local/`, para evitar secretos de ejemplo y cookies `Secure` en desarrollo HTTP. Edite su archivo local sin sobrescribir la contraseña ya generada. En local conviene omitir `BT_DB_URL`: `dev` elige `barberturno` y `test` elige `barberturno_test`.

| Variable | Uso |
|---|---|
| `BT_DB_URL` | Desarrollo: `jdbc:postgresql://localhost:5433/barberturno`; pruebas: `jdbc:postgresql://localhost:5433/barberturno_test` |
| `BT_DB_USER` | `barberturno` |
| `BT_DB_PASSWORD` | Contraseña local del rol de aplicación |
| `BT_JWT_SECRET` | Secreto Base64 con ≥ 32 bytes decodificados; obligatorio en `prod` |
| `BT_ADMIN_CORREO`, `BT_ADMIN_PASSWORD`, `BT_ADMIN_NOMBRE` | Administrador inicial |
| `BT_COOKIE_SECURE` | `false` por defecto en dev/test; debe ser `true` en producción |

Los perfiles común, `dev`, `test`, `demo` y `prod` están configurados. La autenticación y la creación del administrador están implementadas (T-10); véase [arquitectura §9](docs/arquitectura.md#9-configuración-y-entornos).

## Arranque y pruebas del backend

Desde la raíz, fije el JDK 21 en la sesión PowerShell (sin modificar otras instalaciones):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Set-Location backend
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev'
```

La API usa `http://localhost:8080`; `GET /actuator/health` devuelve exactamente `{"status":"UP"}` sin detalles. En `dev`, Swagger está en `http://localhost:8080/swagger-ui.html` y OpenAPI en `/v3/api-docs`; ambos están deshabilitados por defecto en los demás perfiles. La autenticación usa JWT HS256 de ocho horas en la cookie HttpOnly BT_SESION y CSRF para toda escritura. GET /api/auth/sesion devuelve 401 sin sesión y emite XSRF-TOKEN; con sesión devuelve la identidad pública. Las demás rutas de API siguen cerradas hasta su tarea. No se crean sesiones HTTP ni se registran contraseñas o tokens.

`verify` ejecuta tanto `*Test` como `*IT` con el perfil `test` y PostgreSQL real. Reportes: `backend/target/surefire-reports/` y `backend/target/site/jacoco/index.html`; el umbral de cobertura de reservations y scheduling es ≥ 70 % (T-09). En Linux/macOS use `./mvnw`; está marcado como ejecutable en Git.

### Demostración reproducible (T-32)

Configure `BT_DEMO_PASSWORD` en el entorno del proceso o en el archivo local privado.
Elija una clave exclusiva de demostración que cumpla RN-25 (8–72 caracteres, letra y dígito,
máximo 72 bytes UTF-8). Se usa para las cuentas ficticias `cliente@ejemplo.test`,
`ana@ejemplo.test`, `luis@ejemplo.test`, `carlos@ejemplo.test` y `miguel@ejemplo.test`.
Si no hay ADMIN activo después del inicial de T-10, se crea `admin-demo@ejemplo.test` con esa clave.
El ADMIN inicial conserva su propia contraseña. No hay contraseña demo predeterminada;
si falta `BT_DEMO_PASSWORD`, se emite un WARN y se omite toda la carga.

Para una demostración académica local puede usar el ejemplo público
`$env:BT_DEMO_PASSWORD = 'DemoSustentacion2026'`. Este valor es ficticio y exclusivo de la
demo; para conservar una base con acceso privado, elija su propia clave antes de la primera carga.

Desde `backend/`, con JDK 21:

```powershell
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev,demo' '-Dspring-boot.run.arguments=--barberturno.reloj-fijo=2026-09-28T09:00:00-05:00'
```

También puede arrancar el jar desde la raíz:

```powershell
& "$env:JAVA_HOME\bin\java.exe" -jar backend/target/barberturno-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev,demo --barberturno.reloj-fijo=2026-09-28T09:00:00-05:00
```

Se importan los dos servicios, Carlos y Miguel, sus jornadas de lunes a sábado (09–13 y 14–18),
K1 del 01/10/2026 (16–17, Carlos, «Trámite») y las cinco reservas del prototipo con sus fechas
y estados exactos. Los identificadores son generados: la auditoría conserva `referenciaDemo`
con BT-100…BT-104 para reconocer sus equivalencias. La carga de estas instantáneas históricas,
incluida la completada del domingo 27/09, conserva sus datos sin ejecutar acciones del cliente.
Cada reserva importada recibe una auditoría y avisos al cliente y al barbero.

El marcador `cliente@ejemplo.test` evita repetir la carga y conserva las ediciones al reiniciar.
Use una base de desarrollo preparada para la demo: no se sobrescriben servicios existentes;
si su descripción, duración, precio o estado difieren, la carga falla y se revierte completa.
Los correos demo deben estar libres antes de la primera carga. No se borra ni reinicia información.

La comprobación de T-32 preparó la base local exclusiva `barberturno_demo_t32`, propiedad del
rol `barberturno`, y conservó allí los datos ficticios. Para usarla, añada al arranque del jar
`--spring.datasource.url=jdbc:postgresql://localhost:5433/barberturno_demo_t32`.
En otro equipo, un administrador de PostgreSQL puede prepararla con
`CREATE DATABASE barberturno_demo_t32 OWNER barberturno;`.
Consulte el catálogo después de completar el arranque: `health UP` puede responder
antes de que el runner confirme la transacción de carga.

El reloj fijo solo se admite en `demo` y `test`; en `dev` solo se ignora y en `prod`
la propiedad, incluso vacía, impide arrancar antes de abrir conexiones. Sin propiedad se usa
el reloj real: las fechas de 2026 se conservan, pero la disponibilidad descarta lo pasado.
Detenga el servidor con Ctrl+C al terminar.

La corrida XLSX tiene un escenario independiente de la demo del prototipo:
`CorridaManualIT` reproduce sus ocho pasos mediante la API con login y CSRF reales,
avanza el reloj para atender R102 y concilia tres reservas, ocho auditorías y ocho avisos
a clientes (Ana: cuatro; Luis: cuatro), más cinco avisos a Carlos por RN-15.
`DatosDemoRunnerIT` comprueba perfiles del reloj, ausencia de clave, rollback, conservación
del ADMIN, reinicios completos sin duplicados y disponibilidad del 01/10.

```powershell
.\mvnw.cmd '-Dtest=CorridaManualIT,DatosDemoRunnerIT' test
```

### Obtener una sesión en desarrollo

Primero consulte `GET /api/auth/sesion` y conserve la cookie `XSRF-TOKEN` aunque la respuesta sea 401. Envíe su valor en `X-XSRF-TOKEN` junto con la cookie al registrar o iniciar sesión:

```http
POST /api/auth/registro
Content-Type: application/json
X-XSRF-TOKEN: <valor de la cookie XSRF-TOKEN>

{"nombre":"Cliente de prueba","correo":"cliente@ejemplo.test","telefono":"999111222","password":"ClaveCliente123","aceptaPrivacidad":true}
```

El ejemplo es exclusivamente ficticio. El registro responde 201 y fija `BT_SESION`; conserve ambas cookies para las siguientes solicitudes. `POST /api/auth/login` recibe `{"correo":"cliente@ejemplo.test","password":"ClaveCliente123"}` y responde 200. El JWT solo se acepta por cookie. Login y registro sustituyen una cookie inválida o revocada sin bloquear el acceso (DA-22/T-45). En las demás rutas, el token inválido recibe 401 y la respuesta borra BT_SESION; la siguiente petición pública llega sin esa cookie. CSRF sigue siendo obligatorio. `POST /api/auth/logout`, también con CSRF, responde 204 y borra `BT_SESION`, incluso si ya había caducado. Angular envía automáticamente XSRF en el mismo origen; las pantallas de identidad ya están disponibles (T-12).

Para crear el administrador inicial, configure `BT_ADMIN_CORREO`, `BT_ADMIN_PASSWORD` (RN-25) y `BT_ADMIN_NOMBRE` en el entorno o en su archivo local privado antes de arrancar en `dev`. Solo se crea si no existe un ADMIN activo; no requiere teléfono ni cambio de contraseña. Si faltan valores en dev/test, se informa sin crear una cuenta. Nunca hay credenciales administrativas predeterminadas.

`BT_JWT_SECRET` es Base64 y debe decodificar al menos 32 bytes. Si se omite en dev/test se genera una clave aleatoria al arrancar: las sesiones caducan al reiniciar. En producción es obligatorio. Cinco fallos consecutivos bloquean la cuenta durante quince minutos, con mensajes genéricos.

Después de verify, puede arrancar el jar en desarrollo desde la raíz del repositorio:

```powershell
& "$env:JAVA_HOME\bin\java.exe" -jar backend/target/barberturno-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

Detenga el servidor con Ctrl+C. Para comprobar producción, desde `backend/`:

```powershell
& "$env:JAVA_HOME\bin\java.exe" -jar target/barberturno-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

Sin las variables obligatorias, ese comando falla explícitamente antes de abrir el pool; solo informa sus nombres. Los secretos locales no se cargan en `prod`. [Evidencias de T-02](docs/pruebas/t-02.md).

## Documentación Javadoc

Con JDK 21 y las dependencias Maven ya descargadas, desde `backend/`:

~~~powershell
.\mvnw.cmd -o javadoc:javadoc
~~~

El HTML completo queda en [backend/target/reports/apidocs/index.html](backend/target/reports/apidocs/index.html).
La versión 3.12.0 del plugin procede del parent de Spring Boot. La generación usa UTF-8,
sin enlaces externos, con `doclint=all` y `failOnWarnings=true`. `verify` ejecuta
`javadoc-no-fork` sin repetir fases previas del ciclo.

**Estado de T-40: Hecha.** `mvnw.cmd verify` genera el Javadoc con `doclint=all` y `failOnWarnings=true`: cualquier aviso hace fallar el build (DA-20). Los nueve constructores públicos que antes eran implícitos se declararon vacíos y documentados (corrección 042b), con el mismo bytecode. Detalle en la [evidencia T-40](docs/pruebas/t-40.md) y la [revisión](docs/pruebas/revision-t-40.md).

Desde la raíz, compruebe enlaces locales y pruebe el verificador sin dependencias (Node 20+ o 24):

~~~powershell
node tools/verificar-enlaces-html.mjs backend/target/reports/apidocs
node --test tools/fixtures-enlaces-html/verificar.test.mjs
~~~

La [muestra para la exposición](entregables/apf2-final/javadoc/LEEME.md) incluye fuentes exactas
por paquete y HTML de ReglasTemporales, CalculadoraFranjas y PoliticaTransiciones.
Regeneración desde `backend/`, seguida de comprobación desde la raíz:

~~~powershell
.\mvnw.cmd -o -P javadoc-muestra javadoc:javadoc
Set-Location ..
node tools/verificar-enlaces-html.mjs entregables/apf2-final/javadoc/html
~~~

## Recorrido para la sustentación

Guion de **7–9 minutos**, basado en `docs/apf2/LEEME.txt` y el informe APF2 §16. Consulte el [registro de aceptación](docs/pruebas/aceptacion.md), la [plantilla de usabilidad](docs/pruebas/usabilidad-plantilla.md) y el [informe E2E](docs/pruebas/e2e/index.html) para defender los resultados medidos.

Prepare la base antes de exponer: la carga demo conserva ediciones y no reinicia el guion. `barberturno_demo_t32` contiene datos ficticios conservados; revise su estado sin borrar información. Las referencias BT-100…BT-104 aparecen en la auditoría como `referenciaDemo`; el código visible es generado, así que identifique también cliente, fecha y hora.

En PowerShell, configure JDK 21 y proporcione la contraseña ficticia solo al entorno del proceso (la misma de la primera carga si las cuentas ya existen). El ADMIN inicial conserva su contraseña; configure sus variables ficticias `BT_ADMIN_*` en el entorno antes de la primera carga o use el ADMIN demo si se creó. No anote claves en el guion ni en capturas.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$claveDemo = Read-Host 'Contraseña ficticia de demo (RN-25)' -AsSecureString
$env:BT_DEMO_PASSWORD = [Net.NetworkCredential]::new('', $claveDemo).Password
cd backend
.\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=dev,demo' '-Dspring-boot.run.arguments=--barberturno.reloj-fijo=2026-09-28T09:00:00-05:00 --spring.datasource.url=jdbc:postgresql://localhost:5433/barberturno_demo_t32'
```

En otra terminal active Node 24.21.0 con fnm según la sección de arranque frontend y ejecute `npm start` desde `frontend/`; abra `http://localhost:4200`. Espere al catálogo de Carlos y Miguel: health puede responder antes de completar la carga. Clientes: `cliente@ejemplo.test`, `ana@ejemplo.test`, `luis@ejemplo.test`; barberos: `carlos@ejemplo.test`, `miguel@ejemplo.test`; administrador: `BT_ADMIN_CORREO` o `admin-demo@ejemplo.test` si se creó. Las cuentas demo comparten `BT_DEMO_PASSWORD`; el ADMIN inicial puede usar otra clave.

Antes de exponer prepare como ADMIN una reserva asistida de Ana, Barba con Carlos, **28/09/2026 09:10**, comprobando que la franja esté libre. A las 09:00 entra en la ventana de atención; esta preparación reproduce E2E sin cambiar el reloj ni las reglas. Para el conflicto use dos sesiones independientes de navegador, Ana y Luis.

| Recorrido | Guion y resultado que mostrar | Tiempo |
|---|---|---|
| 1 · Cliente | Reserve Corte clásico con Carlos el 01/10 en franja libre. Muestre tres pasos, Mis citas y aviso; reprograme a otra franja libre y cancele. Hora siempre de Lima. | 2 min |
| 2 · BT-104 | En Mis citas ubique la equivalente del 28/09 a las 10:00. Con reloj 09:00 falta una hora: sin Reprogramar/Cancelar y con ayuda del límite. La API también aplica CP-06. | 45 s |
| 3 · Barbero | Como Carlos, agenda Día 28/09: inicie y complete la atención preparada de 09:10. Cambie a Semana y confirme la equivalente BT-100 del 29/09 a las 11:00. Muestre su historial. | 1 min 30 s |
| 4 · Administrador | Edite servicio y jornada compatible. Bloqueo 01/10 10:10–10:20 cruza BT-101: conflicto. Cree otro en franja libre (K1 16–17 ya viene en demo). En Reportes filtre 27/09–01/10 y concilie estados/agrupaciones con las filas. | 2 min |
| 5 · Conflicto | Ana y Luis consultan la misma franja, por ejemplo 02/10 11:00 si está libre. Confirmen: una 201 y otra 409 con aviso/recarga; elija la contigua. El ensayo secuencial muestra disponibilidad; concurrencia real acreditada por CP-03 y E2E 06. | 1 min 15 s |

Total orientativo **7 min 30 s**, más transiciones y explicación hasta 9 min. Termine ambos servidores con Ctrl+C, retire la clave de esa terminal con `Remove-Item Env:BT_DEMO_PASSWORD` y cierre las sesiones. No ejecute `verify` ni E2E con estos servidores abiertos.
## Arranque y pruebas del frontend

Node **24.21.0** se instala con fnm 1.38.1 para este proyecto, sin cambiar el Node global. La raíz contiene `.node-version`; `frontend/package.json` exige `^24.15.0`. Desde la raíz, en otra terminal PowerShell:

```powershell
$env:Path = 'C:\Users\limas\AppData\Local\Microsoft\WinGet\Packages\Schniz.fnm_Microsoft.Winget.Source_8wekyb3d8bbwe;' + $env:Path
fnm install 24.21.0
fnm env --use-on-cd --version-file-strategy recursive --shell powershell | Out-String | Invoke-Expression
fnm use
node -v
npm -v
Set-Location frontend
npm ci
npm start
```

La búsqueda recursiva permite que fnm encuentre `.node-version` también desde `frontend/`. Repita la activación de fnm en cada sesión; no use `nvm use`. Versiones verificadas: Node `v24.21.0`, npm `11.19.0`.

Según DA-19, npm 11 deniega por defecto los scripts de instalación y registra las denegaciones en `frontend/package.json` (`allowScripts`); para aprobar uno, primero se documenta el motivo en DA-19 y luego se ejecuta `npm install-scripts approve <paquete>` desde `frontend/`. Playwright y axe no requieren aprobar scripts: los navegadores se descargan explícitamente.

### Recorrido E2E local (T-34)

Con Node 24.21.0 activo mediante fnm, PostgreSQL 18 en 5433 y el rol de aplicación
configurado en el entorno o en `.local/barberturno.env`, ejecute desde `frontend/`:

```powershell
npm ci
$env:PLAYWRIGHT_BROWSERS_PATH = Join-Path $PWD 'tmp/navegadores'
New-Item -ItemType Directory -Force tmp/descargas | Out-Null
$env:TEMP = Join-Path $PWD 'tmp/descargas'
$env:TMP = $env:TEMP
npx playwright install chromium firefox
npm run e2e
```

La descarga se hace una vez. `npm run e2e` fija JDK 21 únicamente en su proceso,
empaqueta el jar con `-Pcon-frontend` y ejecuta los doce escenarios en Chromium y
Firefox, a 1440 × 900 y 360 × 800, con zona `Europe/Madrid`. La fixture usa
`dev,demo`, el reloj fijo del 28/09/2026 a las 09:00 Lima y el puerto 18034;
genera credenciales ficticias efímeras en el entorno y detiene el jar al terminar.
No necesita arrancar Angular ni el backend por separado.

Utiliza exclusivamente `barberturno_test`, **vaciando sus ocho tablas de negocio antes y después de cada
proyecto**; conserva Flyway. No ejecute `verify`, otra suite PostgreSQL ni la
aplicación a la vez. La suite comprueba conexiones y puertos antes de empezar y
usa `frontend/tmp/e2e.lock` para impedir dos ejecuciones E2E simultáneas.
Tras una interrupción externa, compruebe que no queda su jar antes de retirar
ese archivo de bloqueo; el cierre normal lo retira automáticamente.

El informe HTML con los resultados de axe se guarda en
[docs/pruebas/t-55/e2e/index.html](docs/pruebas/t-55/e2e/index.html), sin videos ni trazas.
El arnés compila con las dependencias ya instaladas y empaqueta sin ejecutar `npm ci`.
Para las capturas de la propuesta T-55, ejecute `npm run e2e:capturas` por separado:
36 casos verifican axe, desplazamiento horizontal, teclado y foco en Chromium y
Firefox a 1440 y 360 px. Los PNG de ambos navegadores y sus auditorías se guardan en
`docs/pruebas/t-55/capturas/{chromium,firefox}/`, incluidos estados de carga,
vacío, error y contraseña temporal simulados. Consulte el
[índice de capturas](docs/pruebas/t-55/capturas/indice.md).
`npm run lint` también comprueba los tipos de `e2e/`; `format:check` incluye la
suite. El empaquetado E2E omite la ejecución de pruebas Maven y no sustituye a
`mvnw.cmd verify`. La CI conserva su verificación habitual; los E2E se ejecutan
en local. La prueba automatizada de pasos/tiempo no sustituye la evaluación con
cinco participantes de CP-11 (P-07).

La SPA se sirve en `http://localhost:4200`. `npm start` carga `proxy.conf.json` desde `angular.json`: `/api` se reenvía a `http://localhost:8080`. Arranque el backend en `dev` desde `backend/` para usarlo. Sin una sesión, `GET http://localhost:4200/api/x` devuelve 401. Detenga cada servidor con Ctrl+C.

La página inicial contiene la barra Material «BarberTurno», un tema M3 generado desde navy `#173c4d` y teal `#087f8c`, y locale `es-PE`. HttpClient usa la cookie `XSRF-TOKEN` y la cabecera `X-XSRF-TOKEN`. El servidor emite la cookie y verifica la cabecera en toda escritura (T-10/T-11). La SPA carga la sesión antes de arrancar; abre /ingresar sin sesión y redirige a /reservar (CLIENTE) o /agenda (personal) tras el acceso. La reserva guiada y Mis citas están disponibles para el cliente; /agenda ofrece día/semana, atención y auditoría para BARBERO y ADMIN, con reprogramación y cancelación administrativa por permisos del servidor. /registro incluye el aviso de privacidad académico; /perfil permite editar nombre y teléfono, con correo de solo lectura. Una contraseña temporal obliga a /cambiar-password.

Calidad del frontend, con Node activo y desde `frontend/`:

```powershell
npm run lint
npm run format:check
npm test -- --watch=false
npm run build
```

`npm run format` aplica Prettier únicamente al frontend. El build deja la SPA en `frontend/dist/frontend/browser/index.html`; dependencias, caché, cobertura y salida quedan ignoradas por Git. `package-lock.json` está versionado. [Evidencias de T-03](docs/pruebas/t-03.md).

Prueba de hora de Lima desde frontend, también con otra zona del proceso:

~~~powershell
$env:TZ = 'Europe/Madrid'
npm test -- --watch=false --include=src/app/core/tiempo/fecha-lima-pipe.spec.ts
Remove-Item Env:TZ
~~~

Recorrido HTTP de identidad (sin navegador), desde la raíz y con Node 24.21.0 activo:

~~~powershell
./frontend/tools/verificar-identidad-http.ps1
~~~

Requiere PowerShell 7, PostgreSQL 18 en 5433, la credencial local de desarrollo y puertos 8080/4200 libres. Inicia backend dev y ng serve, conserva cookies con WebRequestSession, comprueba CSRF, registro, perfil y logout; elimina únicamente la cuenta ficticia creada por id y correo y detiene sus servidores incluso si falla. Los logs locales del ensayo quedan en frontend/*.log, ignorados por Git. [Evidencia T-12](docs/pruebas/t-12.md).

Recorrido HTTP y visual de catálogo, desde la raíz y con Node 24.21.0 activo:

~~~powershell
pwsh -NoProfile -File ./frontend/tools/verificar-catalogo-http.ps1
~~~

Requiere PowerShell 7, PostgreSQL 18 en 5433, la credencial local de desarrollo, Edge instalado en su ruta habitual de Windows y puertos 8080/4200 libres. Por seguridad exige una base de desarrollo sin usuarios: así identifica el ADMIN inicial creado exclusivamente para este ensayo. Genera valores ficticios BT_ADMIN_* solo en el entorno del proceso y los restaura al terminar. Arranca backend dev y Angular, accede por el proxy, crea/lista/edita servicios y barberos, comprueba CSRF en las seis escrituras, desactiva/reactiva y verifica tablas y diálogos a 1280/360 px con Edge headless. La limpieza autorizada para este ensayo elimina solo sus IDs (servicio, perfil de barbero y las dos cuentas) y detiene sus árboles de procesos incluso si falla. Logs, capturas y perfil temporal del navegador quedan en frontend/tmp/, ignorado por Git; no se imprimen credenciales ni cookies. [Evidencia T-17](docs/pruebas/t-17.md).
Recorrido HTTP y visual de horarios (en la rama `tarea/T-18-horarios-bloqueos` mientras T-18 esté bloqueada por RA-02), con Node 24.21.0 activo:

~~~powershell
pwsh -NoProfile -File ./frontend/tools/verificar-horarios-http.ps1
~~~

Requiere los mismos recursos locales y la base dev sin usuarios que el recorrido de catálogo. Crea un ADMIN y un barbero ficticios, guarda y consulta la semana, comprueba el 400 por índice y ocho rechazos CSRF, crea/borra bloqueos individuales y en lote. Edge comprueba 1280/360 px y horas de Lima con la zona del navegador en Madrid. Limpia únicamente los IDs propios, restaura el entorno y detiene los servidores incluso si falla; los logs y capturas quedan ignorados. El 409 de jornada se cubre en JornadaIT mientras no exista la API pública de reservas. [Evidencia y bloqueo T-18/T-42](docs/pruebas/t-18.md).
Recorrido HTTP y visual de reserva/reprogramación (T-26), con Node 24.21.0 activo:

~~~powershell
.\frontend\tools\verificar-reserva-http.ps1
~~~

Requiere PowerShell 7, el JAR de `backend verify`, puertos 8080/4200 libres, Edge local y PostgreSQL 18 en 5433 con la base dev sin usuarios. La credencial de BD se carga solo en el proceso desde `.local/barberturno.env`. El ensayo genera `BT_ADMIN_*` ficticios en el entorno del proceso y usa el administrador inicial de T-10, sin modificar cuentas ni el archivo local. Arranca dev y el proxy Angular; registra un cliente, consulta disponibilidad, crea y reprograma con cookies/CSRF. Comprueba DA-21 con catálogo editado y desactivado, y la vista a 360/1440 px en Europe/Madrid, incluida la restauración tras login. Guarda capturas en `frontend/tmp/` (ignoradas por Git), limpia exclusivamente sus registros por ID —incluido el ADMIN inicial— y detiene sus servidores/navegadores en `finally`. [Evidencia de T-26](docs/pruebas/t-26.md).

Recorrido HTTP y visual de Mis citas y avisos (T-27), con Node 24.21.0 activo:

~~~powershell
.\frontend\tools\verificar-mis-citas-http.ps1
~~~

Requiere los mismos recursos locales y la base dev sin usuarios que el recorrido de T-26.
Crea un ADMIN inicial con valores ficticios solo en el proceso, prepara catálogo y jornada por API,
registra un cliente y crea su reserva. Edge en Europe/Madrid comprueba la tarjeta y el contador,
marca un aviso, cancela con versión y motivo, y marca todos: contador 1 → 0 → 1 → 0.
También verifica filtros, historial y vistas de 1440/360 px; HTTP comprueba CSRF y el resultado persistido.
Limpia exclusivamente sus IDs y detiene servidores y navegador en finally. Logs y capturas en
frontend/tmp/ (ignorados). [Evidencia T-27](docs/pruebas/t-27.md).

Recorrido HTTP y visual de Reportes (T-30), con Node 24.21.0 activo y después de `backend/mvnw.cmd verify`:

~~~powershell
.\frontend\tools\verificar-reportes-http.ps1
~~~

Requiere PowerShell 7, JDK 21, PostgreSQL 18 en 5433, el JAR de verify, Edge local, puertos 8080/4200 libres y dev sin usuarios. Crea el ADMIN inicial de T-10 con `BT_ADMIN_*` ficticias solo en el proceso, prepara servicio/barbero/jornadas como ADMIN y registra un CLIENTE que crea tres reservas por API (este recorrido conserva el autoservicio de T-30). El ADMIN cancela una, compara el resumen y las tres páginas del historial por el proxy con cuatro combinaciones de filtros y comprueba los rechazos por rol y rango. Edge en Europe/Madrid verifica `/admin/reportes`, seis estados y ceros, filtros de catálogo inactivo, barras etiquetadas, horas de Lima y adaptación a 1440/360 px. Limpia solo sus IDs, restaura el entorno y detiene los procesos en `finally`; logs y capturas quedan ignorados en `frontend/tmp/`. No ejecute otra suite PostgreSQL ni otro backend durante el ensayo. [Evidencia T-30](docs/pruebas/t-30.md).

E2E (`npx playwright test`) se incorporará en T-34.

## Medición del porcentaje de Java

Desde la raíz, con Node 20 o 24 (sin instalar dependencias):

```powershell
node tools/medir-java.mjs
node tools/medir-java.mjs --json
node tools/medir-java.mjs --escribir
node tools/medir-java.mjs --verificar-fixtures
node --test tools/verificar-medicion.test.mjs
```

El medidor de T-05 cuenta LOC físicas sin comentarios ni líneas vacías de Java, TS, HTML, SCSS/CSS y SQL en `backend/src`, `frontend/src`, `frontend/e2e` y `perf/`. Informa Java con y sin pruebas; la carga es un subconjunto de pruebas y se desglosa aparte. Las exclusiones aparecen con su motivo, incluida la paleta generada de Material. `--json` incluye el detalle por archivo; `--escribir` añade una sección fechada a la [medición acumulada](docs/pruebas/medicion-java.md), y puede combinarse con `--json`.

Las plantillas TS se cuentan como literales opacos, sin analizar sus interpolaciones; el analizador no interpreta regex TS ni dollar quoting SQL. El commit identifica HEAD; se cuenta el árbol de trabajo, por lo que conviene medir sin cambios en las fuentes. RA-02 es informativa, sin umbral, por decisión del responsable del 04/10/2026 (P-02 resuelta); el requisito académico es implementar el backend en Java. [Evidencia de T-05](docs/pruebas/t-05.md).

Recorrido HTTP y visual de Agenda (T-28), con Node 24.21.0 activo y después de backend/mvnw.cmd verify:

~~~powershell
.\frontend\tools\verificar-agenda-http.ps1
~~~

Requiere JDK 21, PostgreSQL 18 en 5433, el JAR de verify, Edge local, puertos 8080/4200 libres y dev sin usuarios para reconocer su ADMIN inicial. Crea ADMIN con BT_ADMIN_* ficticias solo en el proceso, barbero/servicio/jornadas y cliente por API; cambia la contraseña temporal del barbero por API. Comprueba las filas, motivos obligatorios de ADMIN y el BARBERO sin selector a 1440/360 px, con Edge en Europe/Madrid. Luego ajusta exclusivamente su reserva ficticia a un minuto antes del reloj real (inicio/fin y versión), consulta la agenda del día, inicia/completa por HTTP y consulta la auditoría como ADMIN. Verifica CSRF, rol y versión antigua. No promueve roles por SQL. Limpia por IDs y detiene sus procesos en finally; logs/capturas quedan en frontend/tmp/, ignorado. No ejecute otra suite PostgreSQL ni otro backend durante el recorrido. [Evidencia T-28](docs/pruebas/t-28.md).

## Reserva asistida y gestión de usuarios (T-31)

El ADMIN dispone de **Reserva asistida** en el menú: selecciona un cliente registrado por nombre o correo antes del servicio y la franja. El servidor valida el cliente y la disponibilidad, registra al administrador como creador y actor y confirma la reserva; el límite de tres reservas futuras solo se aplica al autoservicio.

En **Usuarios**, el ADMIN busca clientes o personal, restablece el acceso y activa o desactiva cuentas. La contraseña temporal se entrega en el diálogo existente una sola vez, con Copiar y cierre explícito; su titular debe cambiarla al ingresar. La desactivación revoca sesiones, conserva historia y protege al último ADMIN y la propia cuenta. El estado de acceso de un usuario y la agenda del profesional se gestionan en Usuarios y Barberos respectivamente.

Recorrido HTTP y Edge a 1440/360 px, tras el verify del backend y con Node 24.21.0 activado:

~~~powershell
.\frontend\tools\verificar-usuarios-http.ps1
~~~

Requiere JDK 21, PostgreSQL 18 en 5433, el JAR de verify, Edge local, puertos 8080/4200 libres y dev sin usuarios. Crea ADMIN mediante el inicializador T-10 con BT_ADMIN_* ficticias solo en el proceso y crea el resto por API, sin promoción SQL. Verifica CP-17/19, CSRF, actor y avisos, búsqueda, Copiar, estados y los cuatro pasos. Limpia exclusivamente sus IDs y detiene sus procesos en finally; logs y capturas sin contraseñas quedan en frontend/tmp/, ignorado. No ejecute otra suite PostgreSQL ni otro backend simultáneamente. [Evidencia T-31](docs/pruebas/t-31.md).

## Respaldo y restauración (T-36)

Los scripts `tools/respaldo.sh BASE DIRECTORIO` y `tools/restaurar.sh DUMP BASE_NUEVA ROL [BASE_ORIGEN]` funcionan en Linux y Git Bash. Use los binarios de PostgreSQL 18 con `PG_BIN`, conexión por variables `PG*` y credenciales solo en el entorno o `PGPASSFILE`. Guarde los dumps fuera del repositorio y pause las escrituras durante el respaldo con resumen; la retención es de 14 días y la restauración rechaza destinos existentes.

El [procedimiento de recuperación](docs/pruebas/recuperacion.md) contiene programación diaria, operación y resultados cronometrados. Pruebas de scripts: `sh tools/verificar-respaldo.sh` (sin PostgreSQL). Ensayo real local con PowerShell 7: `.\tools\ensayar-recuperacion.ps1`; crea y retira exclusivamente `barberturno_restore` a partir de la demo. No lo ejecute a la vez que `verify` u otra suite PostgreSQL.

## Integración continua

El workflow [CI](.github/workflows/ci.yml) se ejecuta con cada push a cualquier rama y cada pull request. Dos trabajos independientes en Ubuntu verifican el proyecto:

- **Backend:** Temurin 21, caché de Maven y PostgreSQL `postgres:18`; ejecuta `./mvnw -B -ntp verify` con el perfil `test` y las variables de conexión del servicio efímero.
- **Frontend:** Node tomado de `.node-version`, caché de npm y `npm ci`, `npm run lint`, `npm run format:check`, `npm test -- --watch=false` y `npm run build`. `allowScripts` conserva la denegación de scripts de instalación (DA-19); el lock incluye los binarios opcionales de Linux.

El flujo solo requiere permiso de lectura del repositorio, cancela las ejecuciones anteriores del mismo evento y rama y tiene límites de tiempo por trabajo. Los dos pasos de checkout usan `persist-credentials: false` y no conservan credenciales después de descargar el código. No requiere secretos de GitHub ni el archivo `.local/barberturno.env`: la contraseña del servicio de pruebas es una credencial efímera exclusiva de la CI.

La CI está activa en GitHub Actions y se ejecuta con cada push y pull request. En **Actions → CI → ejecución** se consultan los trabajos; la ejecución de publicación de V2-UX3 quedó en verde. La sección **Artifacts** permite descargar `backend-reportes` (JaCoCo y Surefire), con retención de 7 días cuando hay reportes disponibles. Dentro del artefacto, abra `site/jacoco/index.html` para consultar la cobertura. [Evidencias de T-04](docs/pruebas/t-04.md) · [Publicación V2-UX3](docs/v2/pruebas/v2-ux3/README.md).

## Organización y trabajo

- [AGENTS.md](AGENTS.md): responsabilidades, autonomía y convenciones comunes.
- [CLAUDE.md](CLAUDE.md): instrucciones del arquitecto.
- [Requisitos](docs/requisitos.md): RF, RNF, reglas y trazabilidad.
- [Arquitectura](docs/arquitectura.md): módulos, DDL, API, seguridad y concurrencia.
- [Tareas](docs/tareas.md): estado, dependencias y notas de cierre.
- [Material APF2](docs/apf2/): referencia original congelada; sus bytes y finales de línea se conservan sin normalización.
- [Evidencias](docs/pruebas/): comprobaciones y resultados.
- `tools/db-local.sql`: preparación idempotente de PostgreSQL local.

El historial de T-01 y las tareas de v1 usa ramas `tarea/T-XX-descripcion-corta` y commits Conventional Commits en español con `[T-XX]`. La V2 multibarbería está consolidada en `main` y publicada; el cierre actual se trabaja en `tarea/V2-CIERRE-correcciones` y se registra en [35 · Cierre de la primera versión publicada](docs/v2/35-cierre-primera-version.md).

Los archivos de trabajo usan UTF-8 y LF; `.cmd`, `.bat` y `.ps1` usan CRLF según `.gitattributes`. `docs/apf2/` está exceptuado de la normalización y del formato automático para preservar el original.

## Prueba de carga (T-35, RNF-01)

Proyecto Maven independiente en `perf/`, fuera del build del backend y de la CI. Desde la raíz, con JDK 21:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\backend\mvnw.cmd -B -ntp -f perf/pom.xml test
cd backend
.\mvnw.cmd -B -ntp verify
cd ..
# Ensayo breve y después carga oficial; ejecutar siempre de forma secuencial.
.\perf\ejecutar-carga.ps1 -Usuarios 5 -Segundos 20
.\perf\ejecutar-carga.ps1
```

El script requiere PowerShell 7, puerto 8080 libre, PostgreSQL 18 en 5433, el rol `barberturno`, `BT_DB_PASSWORD`/`BT_JWT_SECRET` en el entorno o en `.local/barberturno.env` y acceso administrativo mediante `.local/pgpass.conf`. Rechaza una `barberturno_perf` preexistente; crea esa base, aplica Flyway arrancando el jar con `dev`, genera datos ficticios y ejecuta 50 usuarios sostenidos durante 300 s. El `finally` detiene su backend y elimina exclusivamente la base creada, también ante un fallo; restaura las variables del proceso. No ejecute `verify`, otro backend ni otra carga simultáneamente contra PostgreSQL.

Se genera una contraseña efímera solo en el entorno, o se acepta `BT_PERF_PASSWORD` externa conforme a RN-25; nunca se muestra ni se guarda en el manifiesto. El generador Java usa semilla 35 y empieza mañana en Lima; `-Fecha yyyy-MM-dd` permite repetir la agenda dentro del horizonte vigente. Crea 200 clientes, 10 barberos, 2 servicios, jornadas lunes–sábado y 30 días con 41,67 % de ocupación mediante reservas asistidas por un ADMIN ficticio (exentas del límite RN-20). Los clientes 100–199 quedan libres para autoservicio.

La mezcla 90/10 corresponde a recorridos: el 10 % incluye XSRF, login, consulta y creación en una franja recién vista. Los domingos pueden no ofrecer franjas y se registran aparte. Solo `409 FRANJA_NO_DISPONIBLE` y `422 LIMITE_RESERVAS_ACTIVAS` son OK esperados, comprobando estado **y** código; los demás fallos cuentan. Se exige p95 de disponibilidad ≤ 2000 ms, errores de disponibilidad y globales < 1 %, y al menos una creación real. La pausa de 1 s forma parte de cada usuario concurrente. Las propiedades de duración y concurrencia solo se reducen en el ensayo breve.

Para extraer un resumen JSON agregado de una ejecución finalizada, use `perf/resumir-carga.ps1 -Ejecucion perf/target/ejecuciones/<ejecución> -Informe perf/target/gatling/<informe> -Salida docs/pruebas/carga/resumen.json`.

Logs por ejecución y metadatos sin secretos en `perf/target/ejecuciones/`; HTML y estadísticas locales en `perf/target/gatling/`, todo ignorado por Git. El resumen compartible se conserva en [docs/pruebas/carga](docs/pruebas/carga/) y la evidencia en [T-35](docs/pruebas/t-35.md). Si no hay permiso para crear la base, el script falla sin tocar otra: la alternativa manual prevista es vaciar y usar exclusivamente `barberturno_test`, comprobar antes que no contiene datos que deban conservarse, adaptar explícitamente la protección de destino y documentarlo; no hay fallback automático que borre datos preexistentes.
