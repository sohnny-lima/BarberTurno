import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { registerLocaleData } from '@angular/common';
import localeEsPe from '@angular/common/locales/es-PE';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ReservaDto } from '../core/modelos/reservas';
import { prepararNegocio } from '../core/negocio/negocio-prueba';
import { ReservaTarjeta } from './reserva-tarjeta';

const reserva = (cambios: Partial<ReservaDto> = {}): ReservaDto => ({
  id: 7,
  codigo: 'BT-107',
  cliente: { id: 1, fichaId: 1, nombre: 'Cliente ficticio' },
  barbero: { id: 2, nombre: 'Barbero ficticio' },
  servicio: { id: 3, nombre: 'Corte clásico' },
  inicio: '2026-12-01T10:00:00-05:00',
  fin: '2026-12-01T10:30:00-05:00',
  duracionMin: 30,
  precioRef: 25,
  estado: 'CONFIRMADA',
  version: 1,
  permisos: { reprogramar: true, cancelar: true, transiciones: [] },
  ...cambios,
});

registerLocaleData(localeEsPe);

describe('Tarjeta de cita: añadir al calendario', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
    prepararNegocio();
  });
  function crear(r: ReservaDto, tique: boolean, ahora = Date.parse('2026-11-30T12:00:00-05:00')) {
    const f = TestBed.createComponent(ReservaTarjeta);
    f.componentRef.setInput('reserva', r);
    f.componentRef.setInput('tique', tique);
    f.componentRef.setInput('ahora', ahora);
    f.detectChanges();
    return f.nativeElement as HTMLElement;
  }

  it('la cita destacada y futura ofrece Google Calendar y el archivo .ics', () => {
    const grupo = crear(reserva(), true).querySelector('.calendario');
    expect(grupo?.getAttribute('aria-label')).toBe('Añadir la cita a su calendario');
    const enlace = grupo!.querySelector('a') as HTMLAnchorElement;
    const url = new URL(enlace.href);
    expect(url.hostname).toBe('calendar.google.com');
    expect(url.searchParams.get('dates')).toBe('20261201T150000Z/20261201T153000Z');
    expect(url.searchParams.get('details')).toContain('BT-107');
    expect(enlace.target).toBe('_blank');
    expect(enlace.rel).toContain('noopener');
    expect(grupo!.querySelector('button')?.textContent).toContain('Otro calendario (.ics)');
  });

  it.each([
    ['una fila compacta', reserva(), false, undefined],
    ['una cita cancelada', reserva({ estado: 'CANCELADA' }), true, undefined],
    ['una cita pasada', reserva(), true, Date.parse('2026-12-02T00:00:00-05:00')],
  ])('no lo ofrece en %s', (_caso, r, tique, ahora) => {
    expect(crear(r, tique, ahora).querySelector('.calendario')).toBeNull();
  });

  it('descarga el .ics localmente', () => {
    const crearUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:prueba');
    const clic = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const el = crear(reserva(), true);
    (el.querySelector('.calendario button') as HTMLButtonElement).click();
    expect(crearUrl).toHaveBeenCalledTimes(1);
    expect((crearUrl.mock.calls[0][0] as Blob).type).toBe('text/calendar;charset=utf-8');
    expect(clic).toHaveBeenCalledTimes(1);
    crearUrl.mockRestore();
    clic.mockRestore();
  });

  it('retira el calendario cuando la cita empieza con la pantalla abierta', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-01T09:59:40-05:00'));
    try {
      const f = TestBed.createComponent(ReservaTarjeta);
      f.componentRef.setInput('reserva', reserva());
      f.componentRef.setInput('tique', true);
      f.detectChanges();
      expect(f.nativeElement.querySelector('.calendario')).not.toBeNull();
      vi.advanceTimersByTime(30_000);
      f.detectChanges();
      expect(f.nativeElement.querySelector('.calendario')).toBeNull();
      f.destroy();
    } finally {
      vi.useRealTimers();
    }
  });
});
