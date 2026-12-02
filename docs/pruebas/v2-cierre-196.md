# V2-CIERRE · Encargo 196 · Integridad de invitaciones y cupos

Fecha: 01/12/2026. Rama exclusiva `tarea/V2-CIERRE-correcciones`, inicio
`0282419ad1b9b6995170bdceb48d83ff5b284122`, desde `main`
`79c2e0165aa1e87754e7ae8e18ff9663bf9b1273`. Decisiones: V2-DA-172/173,
[cierre §2](../v2/35-cierre-primera-version.md#2-decisiones).

## Implementación y alcance

- `InvitacionService.aceptar/registrar`: después de `estadoNegocio`, consulta
  `SuscripcionService.operativa`, con el cálculo existente y el `Clock`.
  Vencida: 409 `SUSCRIPCION_VENCIDA`, antes de cualquier cambio de cuenta,
  membresía o invitación.
- `SuscripcionService.cambiarPlan/iniciarPrueba/registrarPago`: autorización
  global, delimitación con `EjecutorEnNegocio` y una transacción comercial
  que abarca cerrojos, conteo RLS, suscripción, pago y auditoría. Se usa el
  patrón existente de exportación de plataforma (`NOT_SUPPORTED` en la
  entrada y `TransactionTemplate` dentro del ámbito); no se altera RLS.
  El límite es `min(negocio.limite_barberos_activos, plan.limiteBarberos())`.
  Exceso: `LIMITE_BARBEROS_ACTIVOS`, HTTP **422**, que conserva el catálogo
  existente de errores y el comportamiento del alta. Mensaje con el cupo
  efectivo y plan destino, sin desactivar personal automáticamente.
- Javadoc: constructor y `aceptar/registrar` de invitaciones; constructor
  y las tres operaciones comerciales, con ámbito, orden de cerrojos,
  condiciones de rechazo y atomicidad. Clases conservan autor y versión.
- Frontend y README sin cambios: el interceptor presenta `ProblemDetail.detail`
  del servidor y no cambia el arranque ni la forma de ejecutar pruebas.

## Orden de cerrojos

| Camino | Orden resultante |
|---|---|
| Aceptar invitación | Fila invitación → 313131 propietarios → fila cuenta → negocio FOR SHARE → vigencia → escrituras |
| Registrar invitado | Fila invitación → 313131 → negocio FOR SHARE → vigencia → alta cuenta → consumo con el orden anterior |
| Cambiar plan / registrar pago | 141414 cupo → fila suscripción → conteo RLS → escrituras |
| Iniciar prueba | 141414 → fila suscripción → fila cuenta propietaria → cupo → escrituras |
| Alta existente | 141414 → cupo → fila cuenta si se vincula / alta cuenta → perfil |
| Reactivación existente | 141414 → fila cuenta → fila perfil → cupo → escrituras |
| Equipo existente (sin modificar) | 313131 → 141414 → filas de cuenta/perfil |
| Configuración existente (sin modificar) | 141414 → fila negocio |

No se invierte 141414 → filas del alta y reactivación. Equipo tiene un
cerrojo adicional previo (313131); se informa sin reordenar ese servicio.

## Verificación

Entorno observado: Temurin 21.0.8, Maven wrapper 3.9.16, Spring Boot 4.1.1, PostgreSQL 18.6 en
`localhost:5433/barberturno_v2_test`, esquema Flyway 123. Surefire incluye
`*Test` y `*IT` en este proyecto; no usa Failsafe. Sin suite paralela ni
servidor adicional. Los fixtures reutilizan `PlataformaPruebaBase` y
`SuscripcionPruebaBase`, ambas con `DirtiesContext(AFTER_CLASS)`.
El verify completo incluye además las pruebas de migración existentes:
`MigracionPruebaBase` deriva y valida exclusivamente `barberturno_v2_migracion`
como destino de sus reconstrucciones. No toca bases de v1 ni de producción.

Comandos desde PowerShell, con el arnés compartido existente que adquiere
el cerrojo habitual antes de cargar las variables en su proceso:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot'
& 'D:\Proyectos\BarberTurno-v2\.local\mvn-v2-test.ps1' `
  -Worktree 'D:\Proyectos\BarberTurno-saas' `
  -Registro 'target\cierre-196-focal.log' `
  -Argumentos @('-Dtest=InvitacionSuscripcionIT,SuscripcionCupoIT,InvitacionIT,RegistroInvitadoIT,Suscripcion*Test,SuscripcionIT,SuscripcionCsrfIT,SuscripcionPlataformaIT,SuscripcionVencidaIT,CupoBarberosIT,BarberoIT',
    '-Dsurefire.failIfNoSpecifiedTests=false','test')
```

Resultados focales: **250/250**, cero fallos, errores y omisiones;
`BUILD SUCCESS`, 09:25 min.

| Clase | Pruebas | Resultado |
|---|---:|---|
| InvitacionSuscripcionIT (nueva) | 12 | Correctas: aceptación y registro con PILOTO, prueba, pago, gracia, fin exacto de prueba y fin exacto de gracia |
| SuscripcionCupoIT (nueva) | 22 | Correctas: tres rechazos con seis activos, seis aceptaciones con cero/cinco, tres límites locales menores y diez carreras alta/reducción |
| InvitacionIT | 41 | Correctas; incluye CSRF ausente/incorrecto y permisos existentes |
| RegistroInvitadoIT | 38 | Correctas; conserva las guardas CSRF existentes |
| SuscripcionCsrfIT | 15 | Correctas; sin duplicar las pruebas existentes |
| SuscripcionEstadoTest | 6 | Correctas |
| SuscripcionIT | 6 | Correctas |
| SuscripcionPlataformaIT | 2 | Correctas |
| SuscripcionVencidaIT | 2 | Correctas |
| CupoBarberosIT | 22 | Correctas |
| BarberoIT | 84 | Correctas |

Las dos clases nuevas aportan **34** casos. En la carrera, desde cinco activos
con PRO, solo prospera el alta o la reducción: PRO con seis o PLUS con cinco,
y el otro intento devuelve `LIMITE_BARBEROS_ACTIVOS`. Se usan barreras de
dos participantes y esperas acotadas, sin sleeps para coordinar el resultado.

Único verify completo, posterior al focal, mismo arnés y cerrojo:

```powershell
& 'D:\Proyectos\BarberTurno-v2\.local\mvn-v2-test.ps1' `
  -Worktree 'D:\Proyectos\BarberTurno-saas' `
  -Registro 'target\cierre-196-verify.log' -Argumentos @('verify')
```

Verify completo (coordinador, tras el corte de cuota de Codex a las 22:39): **4372/4372**, 0 fallos, errores ni omisiones, JaCoCo y doclint sin avisos, `BUILD SUCCESS` en 55:49 min (`backend/target/cierre-196-verify.log`). Las observaciones posteriores de Gemini g181 (C-3) se corrigen en un commit aparte del coordinador; ver `docs/v2/35-cierre-primera-version.md` §3.

## Incidencias y hallazgos

El primer intento del arnés no inició Maven ni accedió a PostgreSQL:

```text
Excepción al llamar a "Open" con "4" argumentos:
"Access to the path 'D:\Proyectos\BarberTurno-v2\.local\bd-v2-test.lock' is denied."
```

Se solicitó la escalada automática prescrita; sin cambios de ACL, propietarios
ni configuración. Consultas auxiliares con comodines de ruta no expandidos
por PowerShell o nombres supuestos se corrigieron mediante búsqueda por
directorio. No afectaron el código ni las pruebas.

El primer `git add` tampoco escribió el índice:

```text
fatal: Unable to create 'D:/Proyectos/BarberTurno/.git/worktrees/BarberTurno-saas/index.lock': Permission denied
```

Se repitió mediante escalada automática, sin modificar permisos.

Hallazgo documental: `docs/v2/29-saas-comercial.md` §5 habla de 409 al superar
el cupo; `ErrorCodigo.LIMITE_BARBEROS_ACTIVOS` existente define 422. Se conserva
el código expresamente admitido por el encargo, sin modificar contratos ni
documentos del arquitecto. Sin servicios externos, dependencias ni migraciones.

## Commits y cierre

Correcciones: `b1dbcf317098ee0803ade030ca4030e8b37f68f4` (cupo y 22 pruebas),
`ca3b394bb63e70e55da6e5312f890193e6de291c` (invitaciones y 12 pruebas).
Pendiente del cierre de verify. Merge: **ninguno**,
según el encargo; sin push ni despliegue. El hash del último commit documental
se informa al responsable y se resuelve por su asunto en `git log`, para evitar
autorreferencia.
