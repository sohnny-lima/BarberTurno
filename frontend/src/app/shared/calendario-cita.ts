/**
 * Datos de una cita para llevarla al calendario personal del cliente. Solo presentación: no crea ni
 * sincroniza eventos; el cliente decide si los guarda en su calendario.
 */
export interface EventoCita {
  /** Identificador estable del evento (por ejemplo, el código de la reserva). */
  uid: string;
  titulo: string;
  /** Instantes ISO-8601 con desfase, tal como llegan de la API. */
  inicio: string;
  fin: string;
  detalle: string;
}

/** Instante en formato UTC compacto de calendario: 20261201T150000Z. */
function utcCompacto(instante: string | Date): string {
  return new Date(instante)
    .toISOString()
    .replace(/[-:]/g, '')
    .replace(/\.\d{3}/, '');
}

/**
 * Enlace que abre Google Calendar con el evento preparado para que la persona lo guarde. No usa la
 * cuenta de Google de la aplicación ni guarda nada por sí mismo.
 */
export function enlaceGoogleCalendar(evento: EventoCita): string {
  const parametros = new URLSearchParams({
    action: 'TEMPLATE',
    text: evento.titulo,
    dates: `${utcCompacto(evento.inicio)}/${utcCompacto(evento.fin)}`,
    details: evento.detalle,
    ctz: 'America/Lima',
  });
  return `https://calendar.google.com/calendar/render?${parametros.toString()}`;
}

/** Escapa un texto según RFC 5545 (barra invertida, punto y coma, coma y saltos de línea). */
function textoIcs(texto: string): string {
  return texto
    .replace(/\\/g, '\\\\')
    .replace(/;/g, '\\;')
    .replace(/,/g, '\\,')
    .replace(/\r?\n/g, '\\n');
}

/** Archivo iCalendar (.ics) de un solo evento, con líneas CRLF, para Apple, Outlook u otros. */
export function contenidoIcs(evento: EventoCita, emitido: Date): string {
  return [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//BarberIA//Reservas//ES',
    'CALSCALE:GREGORIAN',
    'METHOD:PUBLISH',
    'BEGIN:VEVENT',
    `UID:${textoIcs(evento.uid)}@barberia.reservas`,
    `DTSTAMP:${utcCompacto(emitido)}`,
    `DTSTART:${utcCompacto(evento.inicio)}`,
    `DTEND:${utcCompacto(evento.fin)}`,
    `SUMMARY:${textoIcs(evento.titulo)}`,
    `DESCRIPTION:${textoIcs(evento.detalle)}`,
    'END:VEVENT',
    'END:VCALENDAR',
    '',
  ].join('\r\n');
}
