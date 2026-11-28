import { TestBed } from '@angular/core/testing';
import { CLAVE_PREFERENCIA_TITULOS, PreferenciaTitulos } from './preferencia-titulos';

describe('PreferenciaTitulos', () => {
  const originalLocation = window.location;

  beforeEach(() => {
    localStorage.removeItem(CLAVE_PREFERENCIA_TITULOS);
    delete document.documentElement.dataset['titulos'];
  });

  afterEach(() => {
    localStorage.removeItem(CLAVE_PREFERENCIA_TITULOS);
    delete document.documentElement.dataset['titulos'];
    vi.restoreAllMocks();
  });

  function configurarBusqueda(search: string) {
    const mockLocation = {
      ...originalLocation,
      search,
    };
    Object.defineProperty(window, 'location', {
      configurable: true,
      value: mockLocation,
    });
  }

  it('aplica y persiste la opción cursiva desde el parámetro de búsqueda', () => {
    configurarBusqueda('?titulos=cursiva');
    TestBed.configureTestingModule({
      providers: [PreferenciaTitulos],
    });
    TestBed.inject(PreferenciaTitulos);

    expect(localStorage.getItem(CLAVE_PREFERENCIA_TITULOS)).toBe('cursiva');
    expect(document.documentElement.dataset['titulos']).toBe('cursiva');
  });

  it('aplica y persiste la opción rectos desde el parámetro de búsqueda', () => {
    configurarBusqueda('?titulos=rectos');
    TestBed.configureTestingModule({
      providers: [PreferenciaTitulos],
    });
    TestBed.inject(PreferenciaTitulos);

    expect(localStorage.getItem(CLAVE_PREFERENCIA_TITULOS)).toBe('rectos');
    expect(document.documentElement.dataset['titulos']).toBe('rectos');
  });

  it('ignora un valor no válido en la URL y conserva la preferencia previamente guardada', () => {
    localStorage.setItem(CLAVE_PREFERENCIA_TITULOS, 'cursiva');
    configurarBusqueda('?titulos=invalido');

    TestBed.configureTestingModule({
      providers: [PreferenciaTitulos],
    });
    TestBed.inject(PreferenciaTitulos);

    expect(localStorage.getItem(CLAVE_PREFERENCIA_TITULOS)).toBe('cursiva');
    expect(document.documentElement.dataset['titulos']).toBe('cursiva');
  });

  it('ignora un valor no válido cuando no hay preferencia guardada y aplica el valor por defecto', () => {
    configurarBusqueda('?titulos=otro_formato');

    TestBed.configureTestingModule({
      providers: [PreferenciaTitulos],
    });
    TestBed.inject(PreferenciaTitulos);

    expect(localStorage.getItem(CLAVE_PREFERENCIA_TITULOS)).toBeNull();
    expect(document.documentElement.dataset['titulos']).toBe('rectos');
  });

  it('restaura la preferencia almacenada cuando no existe parámetro en la URL', () => {
    localStorage.setItem(CLAVE_PREFERENCIA_TITULOS, 'cursiva');
    configurarBusqueda('');

    TestBed.configureTestingModule({
      providers: [PreferenciaTitulos],
    });
    TestBed.inject(PreferenciaTitulos);

    expect(document.documentElement.dataset['titulos']).toBe('cursiva');
  });
});
