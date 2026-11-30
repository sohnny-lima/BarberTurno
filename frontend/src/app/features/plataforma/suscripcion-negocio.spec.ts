import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { SuscripcionNegocioDatos } from './suscripcion-negocio';
import { SuscripcionNegocio } from './suscripcion-negocio';

const piloto = {
  plan: 'PRO' as const,
  modalidad: 'PILOTO' as const,
  estado: 'PILOTO' as const,
  operativa: true,
  cancelada: false,
  limiteBarberos: 15,
  funciones: [],
  pagos: [],
};
const datos: SuscripcionNegocioDatos = {
  id: 21,
  nombre: 'Barbería ficticia',
  estadoSuscripcion: 'PILOTO',
};

describe('SuscripcionNegocio', () => {
  let http: HttpTestingController;
  const referencia = { close: vi.fn(), disableClose: false };
  beforeEach(() => {
    referencia.close.mockReset();
    TestBed.configureTestingModule({
      imports: [SuscripcionNegocio],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MAT_DIALOG_DATA, useValue: datos },
        { provide: MatDialogRef, useValue: referencia },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());

  it('solo ofrece iniciar prueba en piloto y advierte que comienzan a descontarse los días', () => {
    const fixture = TestBed.createComponent(SuscripcionNegocio);
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush(piloto);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Iniciar prueba de 7 días');
    fixture.componentInstance.solicitarPrueba();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain(
      'Al iniciar la prueba empezarán a descontarse los 7 días.',
    );
    fixture.componentInstance.iniciarPrueba();
    const peticion = http.expectOne('/api/plataforma/negocios/21/suscripcion/prueba');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toBeNull();
    peticion.flush({ ...piloto, modalidad: 'PRUEBA', estado: 'EN_PRUEBA' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Iniciar prueba de 7 días');
  });

  it('valida meses y muestra el importe devuelto en el historial tras registrar el pago', () => {
    const fixture = TestBed.createComponent(SuscripcionNegocio);
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush(piloto);
    fixture.componentInstance.formularioPago.controls.plan.setValue('PLUS');
    fixture.componentInstance.formularioPlan.setValue({ plan: 'PLUS' });
    fixture.componentInstance.formularioPago.patchValue({
      meses: 13,
      medio: 'YAPE',
      referencia: '',
    });
    fixture.componentInstance.registrarPago();
    http.expectNone('/api/plataforma/negocios/21/suscripcion/pagos');
    fixture.componentInstance.formularioPago.controls.meses.setValue(2);
    fixture.componentInstance.formularioPago.controls.referencia.setValue('operación ficticia');
    fixture.componentInstance.registrarPago();
    const pago = http.expectOne('/api/plataforma/negocios/21/suscripcion/pagos');
    expect(pago.request.method).toBe('POST');
    expect(pago.request.body).toEqual({
      plan: 'PLUS',
      meses: 2,
      medio: 'YAPE',
      referencia: 'operación ficticia',
    });
    pago.flush({ ...piloto, plan: 'PLUS', modalidad: 'PAGADA', estado: 'ACTIVA' });
    const detallePago = {
      id: 8,
      plan: 'PLUS' as const,
      meses: 2,
      montoCentimos: 12345,
      moneda: 'PEN',
      periodoInicio: '2026-11-29T05:00:00Z',
      periodoFin: '2027-01-29T05:00:00Z',
      medio: 'YAPE' as const,
      referencia: 'operación ficticia',
      registradoEn: '2026-11-29T05:00:00Z',
    };
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush({
      ...piloto,
      plan: 'PLUS',
      modalidad: 'PAGADA',
      estado: 'ACTIVA',
      pagos: [detallePago],
    });
    fixture.detectChanges();
    expect(fixture.componentInstance.pagoRegistrado()).toEqual(detallePago);
    expect(fixture.nativeElement.textContent).toContain('123.45');
    expect(fixture.nativeElement.textContent).toContain('operación ficticia');
  });

  it('muestra errores 403 y 409 sin sustituir el detalle del servidor', () => {
    const fixture = TestBed.createComponent(SuscripcionNegocio);
    http
      .expectOne('/api/plataforma/negocios/21/suscripcion')
      .flush({ detail: 'Acceso denegado.' }, { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No tiene permisos para administrar');
    fixture.componentInstance.cargar();
    http
      .expectOne('/api/plataforma/negocios/21/suscripcion')
      .flush({ detail: 'No se puede iniciar la prueba.' }, { status: 409, statusText: 'Conflict' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('No se puede iniciar la prueba.');
  });

  it('impide duplicar un pago si el detalle falla y permite recuperarlo al actualizar', () => {
    const fixture = TestBed.createComponent(SuscripcionNegocio);
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush(piloto);
    fixture.componentInstance.formularioPlan.controls.plan.setValue('PLUS');
    fixture.componentInstance.registrarPago();
    http
      .expectOne('/api/plataforma/negocios/21/suscripcion/pagos')
      .flush({ ...piloto, plan: 'PLUS', modalidad: 'PAGADA', estado: 'ACTIVA' });
    http
      .expectOne('/api/plataforma/negocios/21/suscripcion')
      .flush({ detail: 'No disponible.' }, { status: 503, statusText: 'Unavailable' });
    expect(fixture.componentInstance.detallePagoPendiente()).toBe(true);
    fixture.componentInstance.registrarPago();
    http.expectNone('/api/plataforma/negocios/21/suscripcion/pagos');

    fixture.componentInstance.cargar();
    http.expectOne('/api/plataforma/negocios/21/suscripcion').flush({
      ...piloto,
      plan: 'PLUS',
      modalidad: 'PAGADA',
      estado: 'ACTIVA',
      pagos: [
        {
          id: 9,
          plan: 'PLUS',
          meses: 1,
          montoCentimos: 4000,
          moneda: 'PEN',
          periodoInicio: '2026-11-29T05:00:00Z',
          periodoFin: '2026-12-29T05:00:00Z',
          medio: 'YAPE',
          registradoEn: '2026-11-29T05:00:00Z',
        },
      ],
    });
    expect(fixture.componentInstance.detallePagoPendiente()).toBe(false);
    expect(fixture.componentInstance.pagoRegistrado()?.montoCentimos).toBe(4000);
  });
});
