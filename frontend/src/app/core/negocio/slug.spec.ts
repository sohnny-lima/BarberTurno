import { esSlug, slugDesdeTexto } from './slug';

describe('Utilidades de nombre corto de barbería (slug)', () => {
  it.each(['barberturno', 'sur', 'barberia-centro-2', 'a1'])(
    'esSlug acepta el nombre corto válido %s',
    (valor) => {
      expect(esSlug(valor)).toBe(true);
    },
  );

  it.each(['', ' ', 'Sur', 'mi barberia', '-sur', 'sur-', 'mi--barberia', 'sur/reservar', 'a_b'])(
    'esSlug rechaza el formato no válido %s',
    (valor) => {
      expect(esSlug(valor)).toBe(false);
    },
  );

  it('slugDesdeTexto acepta un nombre corto directo con espacios laterales', () => {
    expect(slugDesdeTexto('  barberturno  ')).toBe('barberturno');
    expect(slugDesdeTexto('barberia-sur')).toBe('barberia-sur');
  });

  it.each([
    ['https://ejemplo.test/n/sur', 'sur'],
    ['https://ejemplo.test/n/barberturno/reservar', 'barberturno'],
    ['  https://ejemplo.test/n/barberia-2/reservar?papel=cliente  ', 'barberia-2'],
  ])('slugDesdeTexto extrae el nombre corto desde el enlace %s', (enlace, esperado) => {
    expect(slugDesdeTexto(enlace)).toBe(esperado);
  });

  it.each([
    '',
    '   ',
    'Nombre Invalido',
    'http://ejemplo.test/n/sur/reservar',
    'https://ejemplo.test/negocios',
    'https://ejemplo.test/n/',
    'https://ejemplo.test/n/Sur/reservar',
    'ftp://ejemplo.test/n/sur',
  ])('slugDesdeTexto devuelve null ante una entrada no válida (%s)', (entrada) => {
    expect(slugDesdeTexto(entrada)).toBeNull();
  });
});
