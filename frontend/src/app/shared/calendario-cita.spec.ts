import { contenidoIcs, enlaceGoogleCalendar, EventoCita } from './calendario-cita';

const evento: EventoCita = {
  uid: 'BT-103',
  titulo: 'Corte clásico · Barbería Elegant',
  inicio: '2026-12-01T10:00:00-05:00',
  fin: '2026-12-01T10:30:00-05:00',
  detalle: 'Código BT-103.\nProfesional: Carlos; pago presencial.',
};

describe('calendario-cita', () => {
  it('enlaceGoogleCalendar_preparaElEventoEnUtcConTildes', () => {
    const url = new URL(enlaceGoogleCalendar(evento));
    expect(url.origin + url.pathname).toBe('https://calendar.google.com/calendar/render');
    expect(url.searchParams.get('action')).toBe('TEMPLATE');
    expect(url.searchParams.get('dates')).toBe('20261201T150000Z/20261201T153000Z');
    expect(url.searchParams.get('text')).toBe('Corte clásico · Barbería Elegant');
    expect(url.searchParams.get('details')).toContain('\n');
    expect(url.searchParams.get('ctz')).toBe('America/Lima');
  });

  it('contenidoIcs_usaCrlfYEscapaTextos', () => {
    const ics = contenidoIcs(evento, new Date('2026-11-30T17:00:00Z'));
    const lineas = ics.split('\r\n');
    expect(lineas[0]).toBe('BEGIN:VCALENDAR');
    expect(lineas).toContain('DTSTART:20261201T150000Z');
    expect(lineas).toContain('DTEND:20261201T153000Z');
    expect(lineas).toContain('DTSTAMP:20261130T170000Z');
    expect(lineas).toContain('UID:BT-103@barberia.reservas');
    expect(lineas).toContain(
      'DESCRIPTION:Código BT-103.\\nProfesional: Carlos\\; pago presencial.',
    );
    expect(ics.endsWith('END:VCALENDAR\r\n')).toBe(true);
  });
});
