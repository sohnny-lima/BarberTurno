# BarberIA Proyecto Final

Paquete del Proyecto Final **AC-S18-PROY**, rúbrica **SI53-PROY-2026A**, Integrador I: Sistemas Software (UTP), sección 20058.
Estudiante: Sohnny Walter Lima Infanzón. Docente: Mg. Ing. Juan Barahona Sánchez.
Fecha de corte: **08/12/2026**.

## Contenido

| Archivo | Contenido |
|---|---|
| [BarberIA_Informe_Final.docx](BarberIA_Informe_Final.docx) | Informe editable, portada UTP, índice actualizado, 30 páginas. |
| [BarberIA_Informe_Final.pdf](BarberIA_Informe_Final.pdf) | Exportación del mismo documento, 30 páginas. |
| [BarberIA_Sustentacion.pptx](BarberIA_Sustentacion.pptx) | 16 diapositivas editables y 16 notas del orador, duración prevista 12 minutos. |
| [Guion_Sustentacion.md](Guion_Sustentacion.md) | Secuencia, demo local de 3:30 y preguntas de defensa con archivos y clases. |
| [Matriz_Rubrica.md](Matriz_Rubrica.md) | Evidencia, versión, sección/página y brecha de cada criterio. |
| [fuentes/generadores/](fuentes/generadores/) | Fuentes de generación, diagramas, capturas ficticias reutilizadas y medición Java. Sin node_modules. |

## Versiones de referencia

- Repositorio: [github.com/sohnny-lima/BarberTurno](https://github.com/sohnny-lima/BarberTurno).
- Producción: [BarberIA en Azure](https://barberturno-web-202610-bvbacecef3hpcga6.westus-01.azurewebsites.net).
- Publicación documentada: **c936eb7**, 02/12/2026, mismo código de aplicación que **4eb58ea**, Flyway **123**.
- SHA-256 del jar publicado: `e106effb68614bf4768368da2d987454dec33e17c7a458e6ba280c9a0c2b4ab0`.
- Referencia del árbol para este paquete: **6337dceb3edfc5917765f5f46b615c47baabcac8**; sin diferencias en backend/frontend frente a c936eb7.
- APF3 académico: **3bcd5d0**, 21/10/2026. V2 histórica: jar **115eec7**, informe del 11/11/2026, conservado con [LEEME histórico](../informe-final-v2/LEEME.md).

El estado público se cita de [doc 35](../../docs/v2/35-cierre-primera-version.md). Este paquete no se conectó a Azure ni a bases productivas y no contiene capturas nuevas de producción.

## Estado de la evidencia operativa

Las secciones 10 y 11 y las diapositivas 9–12 incorporan el documento 36 y `docs/v2/pruebas/v2-proy/README.md` con **ESTADO: FINAL (08/12/2026, 20:35 Lima)**. Se citan métricas reales de 720 h, logs ECS y tres tareas Windows con resultado 0, incluida Salud automática. La copia lógica programada acredita 29 tablas/47 filas, 189,3 s y verificación a SQL en 0,3 s. La operación del 08/12 quedó versionada en a002be5 durante la elaboración del paquete; la aplicación sigue en c936eb7.

Se mantiene la limitación de recuperación: la restauración completa en una base local se omitió por credencial administrativa inválida. La comprobación a SQL no la reemplaza. La disponibilidad RNF-02 continúa en observación y PITR en Azure no se da por ensayado. Las métricas incluyen publicaciones anteriores y no representan carga de negocios reales.

## Cómo ejecutar el producto en local

Seguir [README del repositorio](../../README.md), sección de desarrollo multibarbería, y [despliegue](../../docs/despliegue.md). Requiere JDK 21, Node 24.21.0 con fnm y PostgreSQL 18.6 (en el equipo de referencia, localhost:5433). Usar roles y bases V2 separados. Las variables se preparan fuera de Git según `tools/barberturno-v2.env.example`, sin incluir valores aquí.

```powershell
# Desde backend, con JAVA_HOME en JDK 21 y entorno de prueba preparado:
.\mvnw.cmd verify
# Esperar a que termine antes de iniciar desarrollo o cualquier otra suite.
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
# Frontend, en otra sesión con Node 24.21.0 activo:
cd frontend
npm ci
npm start
```

Backend V2: 8081. Interfaz de desarrollo: 4200, proxy a 8081. Para un jar único ejecutar en backend `mvnw.cmd clean verify -Pcon-frontend`. E2E, backend y aplicación se ejecutan de forma secuencial contra PostgreSQL. La demostración requiere datos ficticios previamente preparados con perfiles de desarrollo; nunca cargar el piloto local en producción para esta defensa.

## Límites declarados

- 0 barberías reales en la última comprobación documentada; piloto Elegant/Kusi y aceptación del responsable pendientes.
- CP-11 en 0/5 sesiones humanas. E2E y axe no sustituyen esa validación.
- WhatsApp automatizado solo Sandbox. IA, SMTP y Google implementados pero sin activación productiva. WhatsApp público es un enlace manual opcional.
- Registro público de dueños cerrado; decisiones comerciales y legales pendientes. Sin Caja, Comisiones, multisede ni pasarela.
- PWA publicada; APK pendiente de prueba en teléfono. PITR Azure sin ensayo acreditado.
- Regla permanente de acceso manual a PostgreSQL de octubre pendiente de retirada por el responsable (doc 36 §7); no se da por corregida.
- El verify 4372/4372 precede a C-3; hubo 74/74 focales posteriores. El E2E 136/136 sí usa el jar definitivo.
- Medición nueva: **40,79 % Java de producto**, **56,87 % con pruebas**, Node 24.21.0, HEAD 6337dce; método y exclusiones en `fuentes/generadores/medicion-java.txt`.

La autoría declara apoyo de asistentes de IA bajo decisiones del estudiante. La matriz identifica brechas sin prometer calificación. Los hashes del paquete están en `SHA256SUMS.txt`.
