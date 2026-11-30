# V2-SAAS · Observación de la referencia y lista para publicar

> 29/11/2026 · Encargo del responsable. Parte A: qué capturas y grabaciones de una cuenta de prueba de TotalBarber hacen falta para completar la comparación (doc 29 §1.3). Parte B: lo necesario para publicar la plataforma. **No se ha contratado ningún servicio ni publicado nada en Azure.**

## A. Pantallas y recorridos que hay que observar en TotalBarber
Cómo grabar: cuenta de prueba usada con normalidad, en el navegador; grabación de pantalla (con el audio apagado) o capturas a 1440 px y en el celular. **No** hace falta exportar datos ni instalar extensiones. Tapar o difuminar datos personales reales (clientes, teléfonos, DNI) antes de compartir. Cada punto dice qué queremos saber.

### A1. Alta y configuración inicial
1. Formulario de alta completo y lo que pasa justo después (¿correo de verificación? ¿asistente de inicio?). *Saber si piden verificar el correo y cuántos pasos tiene la configuración.*
2. Asistente o lista de primeros pasos, si existe, entero. *Comparar con nuestros «Primeros pasos».*
3. Datos de la barbería: nombre, dirección, logo, horarios, redes, enlace público y cómo se elige el *slug*.

### A2. Sucursales y equipo
4. Crear una sucursal y cambiar entre sucursales; dónde se ven los límites del plan. *Para diseñar SAAS-P1.*
5. Invitar a un trabajador: pantalla, mensaje que recibe (correo o WhatsApp) y aceptación desde su lado.
6. Roles y permisos disponibles (dueño, administrador, barbero, recepción…), y qué ve cada uno.
7. Horario de cada barbero, descansos, ausencias y días libres.

### A3. Servicios y página pública
8. Alta y edición de un servicio (duración, precio, descripción, foto, barberos que lo hacen).
9. Página pública completa como cliente: elegir servicio, barbero, fecha y hora, datos y confirmación; **el paso «Pagar»**: medios y si es obligatorio. *El 28/11 nos detuvimos en «Fecha».*
10. Confirmación que recibe el cliente y cómo cancela o reprograma.

### A4. Panel diario
11. Agenda por día y por semana, con varias citas y barberos; crear, mover y cancelar una cita desde el panel.
12. Ficha de un cliente: historial, notas, fidelización.
13. Punto de venta y caja: cobrar una cita, vender un producto, cerrar caja. *Para SAAS-P5.*
14. Comisiones: configuración por barbero y servicio, y el reporte mensual. *Para SAAS-P6.*
15. Reportes: qué indicadores, periodos y exportación.

### A5. Suscripción
16. Pantalla del plan durante la prueba: días restantes y avisos.
17. Qué se ve **al vencer la prueba** (bloqueo total, solo lectura o aviso) y en los días previos.
18. Cómo se contrata Plus o Pro: pantalla de pago, medios (tarjeta, Yape, transferencia), boleta o factura.
19. Cambio de plan, cancelación y reactivación.
20. Facturación electrónica SUNAT (solo si la cuenta tiene Pro): emitir una boleta de prueba.

### A6. Celular y mensajes
21. El panel en el celular (agenda y una cita).
22. Recordatorios por WhatsApp: ejemplo de mensaje recibido y su configuración.

Entrega sugerida: una carpeta con los archivos numerados como esta lista (`A1-01-alta.mp4`, `A4-13-caja.png`…). Se analizarán solo como observación de producto, sin reproducir su diseño ni su código (sus términos prohíben la ingeniería inversa).

## B. Lista breve para publicar
### B1. Funciones realmente disponibles hoy
Página pública de reservas por barbería; reserva guiada; agenda por día y semana; Citas con filtros; Mis citas y avisos en la app; clientes con ficha e historial; servicios, precios, horarios y bloqueos; equipo con roles e invitaciones; reportes y exportación a Excel; app instalable (PWA); web de ventas; alta del dueño con prueba de 7 días; planes y suscripciones con cobro manual; «Su plan» y aviso de vencimiento; panel de suscripciones para la plataforma. **Pendientes de probar en real:** acceso con Google, recuperación por correo y la APK en un teléfono. **No disponibles:** WhatsApp en producción, varias sedes, Caja, Comisiones, SUNAT, fidelización.

### B2. Configuración externa necesaria
| Pieza | Qué falta | Quién |
|---|---|---|
| Dominio | Elegir el nombre (doc 31) y comprar `.pe` y `.app` (y `.com` si está libre); DNS hacia Azure; certificado TLS (gestionado por App Service) | Responsable |
| Azure | Aplicar las migraciones V121 y V122 en la base de producción (con respaldo previo), variables nuevas `barberturno.saas.*` y `barberturno.seguridad.limite-registro.*`, dominio personalizado | Responsable autoriza; Claude prepara |
| Correo transaccional | Proveedor SMTP con remitente verificado del dominio (Azure Communication Services Email u otro) y variables `BT_MAIL_*`, `BT_URL_PUBLICA` (D-FN-2) | Responsable |
| Google | Cliente OAuth de Google Cloud, pantalla de consentimiento con el nombre elegido y URI de retorno del dominio | Responsable |
| Cobro | Cuenta de Yape/Plin/transferencia de la empresa, emisión de boletas o facturas de la plataforma (RUC y proveedor de facturación electrónica) | Responsable y contador |
| Textos legales | Términos y privacidad revisados por un abogado; libro de reclamaciones virtual (obligatorio en Perú para servicios al consumidor) | Responsable |
| Android | Nombre definitivo en la TWA, firma, `assetlinks.json` con el dominio nuevo y ficha de Google Play (cuenta de desarrollador, pago único) | Responsable |
| WhatsApp | Solo si se vende Pro: número y cuenta de WhatsApp Business de cada barbería, Tech Provider de Meta | Más adelante |

### B3. Costes estimados (USD/mes salvo indicación; confirmar en las calculadoras oficiales)
| Concepto | Inicio (2–30 negocios) |
|---|---|
| App Service B1 | ≈ 13 |
| PostgreSQL Flexible B1ms | ≈ 13–15 |
| Correo transaccional | < 1 |
| Dominios `.pe` + `.app` (+ `.com`) | ≈ 50–80 al año en total |
| Google Play | 25 una sola vez |
| Facturación electrónica de la plataforma | según proveedor (ofertas en Perú desde ≈ S/30/mes) |
| Pasarela de pago | 0 con cobro manual; ≈ 3,44 % + IGV por cobro con tarjeta si se integra (dato de tercero) |
| WhatsApp e IA | 0 mientras no se venda Pro |

### B4. Decisiones pendientes
D-SAAS-1 nombre (doc 31) · D-SAAS-2 dominio y canales de contacto · D-SAAS-3 cuenta de cobro, IGV y comprobantes · D-SAAS-4 términos y privacidad · D-SAAS-5 retención de datos tras vencer (la exportación de doc 30 ya permite devolverlos) · D-SAAS-6 abrir el registro público · D-SAAS-7 datos reales de Elegant y Kusi · D-FN-2 proveedor de correo · D-5 grabaciones de TotalBarber (parte A).

### B5. Antes de abrir al público (técnico)
Integrar `tarea/V2-SAAS-plataforma` en `main` con su revisión; aplicar V121/V122 con respaldo; activar el limitador (doc 30) y después `barberturno.saas.registro-abierto=true`; regenerar capturas con el nombre elegido (SAAS-P8); probar Google y el correo en real; prueba de humo en producción con una barbería ficticia y su borrado posterior.
