import { describe, expect, it } from 'vitest';
import { carrilesCitas, diaSemanaLima, jornadasDelDia, posicionCita } from './agenda-diseno';
import { RESERVA_PRUEBA } from '../../shared/reserva-prueba';

describe('Diseño visual de la Agenda', () => {
  it('calcula posición y altura según hora y duración', () => {
    expect(posicionCita('2026-10-05T09:30:00-05:00', '2026-10-05T10:00:00-05:00', 570)).toEqual({
      top: 0,
      height: 48,
    });
  });

  it('reparte dos citas solapadas en carriles', () => {
    const primera = {
      ...RESERVA_PRUEBA,
      id: 1,
      inicio: '2026-10-05T09:00:00-05:00',
      fin: '2026-10-05T10:00:00-05:00',
    };
    const segunda = {
      ...RESERVA_PRUEBA,
      id: 2,
      inicio: '2026-10-05T09:30:00-05:00',
      fin: '2026-10-05T10:30:00-05:00',
    };
    const carriles = carrilesCitas([primera, segunda]);
    expect(carriles.get(1)).toEqual({ lane: 0, lanes: 2 });
    expect(carriles.get(2)).toEqual({ lane: 1, lanes: 2 });
  });

  it('considera lunes = 1 y domingo = 7', () => {
    expect(diaSemanaLima('2026-10-05')).toBe(1);
    expect(diaSemanaLima('2026-10-11')).toBe(7);
  });

  it('filtra jornadas del día civil', () => {
    expect(
      jornadasDelDia(
        [
          { diaSemana: 1, horaInicio: '09:00', horaFin: '13:00' },
          { diaSemana: 2, horaInicio: '10:00', horaFin: '18:00' },
        ],
        '2026-10-05',
      ),
    ).toEqual([{ diaSemana: 1, horaInicio: '09:00', horaFin: '13:00' }]);
  });
});
