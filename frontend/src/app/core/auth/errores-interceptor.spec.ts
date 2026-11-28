import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter, Router } from '@angular/router';
import { erroresInterceptor } from './errores-interceptor';
import { SesionService } from './sesion-service';
import { NegocioPublicoApi } from '../api/negocio-publico-api';
import { NegocioActual } from '../negocio/negocio-actual';
import { FormGroup } from '@angular/forms';
import { mostrarErrores } from '../../shared/formulario';

/** El snackbar se decide en una microtarea, después del manejador de la vista. */
const microtareas = () => new Promise<void>((resolver) => queueMicrotask(resolver));

describe('Interceptor de errores', () => {
  let http: HttpClient;
  let peticiones: HttpTestingController;
  let router: Router;
  const abrir = vi.fn();
  beforeEach(() => {
    abrir.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([erroresInterceptor])),
        provideHttpClientTesting(),
        { provide: MatSnackBar, useValue: { open: abrir } },
      ],
    });
    http = TestBed.inject(HttpClient);
    peticiones = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
  });
  afterEach(() => peticiones.verify());
  it('una escritura sin red devuelve un mensaje claro y nunca se reintenta al volver', async () => {
    const error = vi.fn();
    http.post('/api/reservas', {}).subscribe({ error });
    peticiones.expectOne('/api/reservas').error(new ProgressEvent('error'));
    expect(error.mock.calls[0][0].error.detail).toContain('No se reintentará automáticamente');
    window.dispatchEvent(new Event('online'));
    peticiones.expectNone('/api/reservas');
    await microtareas();
    expect(abrir).toHaveBeenCalledWith(expect.stringContaining('falta de conexión'), 'Cerrar', {
      duration: 6000,
    });
  });
  it('un 401 tardío de la cuenta anterior no cierra la nueva sesión', () => {
    const sesion = TestBed.inject(SesionService);
    sesion.cargar().subscribe();
    peticiones.expectOne('/api/auth/sesion').flush({ id: 1, nombre: 'Anterior ficticio' });
    http.get('/api/perfil').subscribe({ error: () => undefined });
    const anterior = peticiones.expectOne('/api/perfil');
    sesion.limpiar();
    sesion.login({ correo: 'otra@ejemplo.test', password: 'Ficticia12345' }).subscribe();
    peticiones.expectOne('/api/auth/login').flush({ id: 2, nombre: 'Otra ficticia' });
    anterior.flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sesion.usuario()?.id).toBe(2);
    expect(router.navigate).not.toHaveBeenCalled();
  });
  it('401 protegida limpia la sesión y navega a ingresar', async () => {
    const sesion = TestBed.inject(SesionService);
    sesion.cargar().subscribe();
    peticiones
      .expectOne('/api/auth/sesion')
      .flush({ id: 1, rol: 'CLIENTE', debeCambiarPassword: false });
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/perfil').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sesion.autenticado()).toBe(false);
    await sesion.esperarLimpieza();
    expect(router.navigate).toHaveBeenCalledWith(['/ingresar'], {
      queryParams: { returnUrl: '/' },
      replaceUrl: true,
    });
  });
  it('401 espera a retirar el historial antes de reemplazar la ruta privada', async () => {
    const sesion = TestBed.inject(SesionService);
    let terminar!: () => void;
    const cierre = new Promise<void>((resolver) => {
      terminar = resolver;
    });
    const retirar = sesion.registrarLimpieza(() => cierre);
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/perfil').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(router.navigate).not.toHaveBeenCalled();
    terminar();
    await sesion.esperarLimpieza();
    expect(router.navigate).toHaveBeenCalledWith(['/ingresar'], {
      queryParams: { returnUrl: '/' },
      replaceUrl: true,
    });
    retirar();
  });
  it('401 de sesión inicial no navega ni muestra error', async () => {
    http.get('/api/auth/sesion').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/auth/sesion').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(router.navigate).not.toHaveBeenCalled();
    await microtareas();
    expect(abrir).not.toHaveBeenCalled();
  });
  it('404 de la consulta pública del nombre no avisa ni navega', async () => {
    TestBed.inject(NegocioPublicoApi)
      .consultar('sur')
      .subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/n/sur/negocio')
      .flush({}, { status: 404, statusText: 'Not Found' });

    await microtareas();
    expect(abrir).not.toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });
  it('401 sin identidad conserva el borrador anónimo de reserva (V2-DA-122)', () => {
    sessionStorage.setItem('barberturno.reserva', 'borrador anónimo');
    http.get('/api/auth/sesion').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/auth/sesion').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sessionStorage.getItem('barberturno.reserva')).toBe('borrador anónimo');
    sessionStorage.clear();
  });
  it('401 con identidad borra también el borrador', () => {
    const sesion = TestBed.inject(SesionService);
    sesion.cargar().subscribe();
    peticiones
      .expectOne('/api/auth/sesion')
      .flush({ id: 1, rol: 'CLIENTE', debeCambiarPassword: false });
    sessionStorage.setItem('barberturno.reserva', 'borrador');
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/perfil').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
  });
  it('401 NO_AUTENTICADO del login muestra el error sin redirigir', async () => {
    http.post('/api/auth/login', {}).subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/auth/login')
      .flush(
        { codigo: 'NO_AUTENTICADO', detail: 'Se requiere una sesión válida.' },
        { status: 401, statusText: 'Unauthorized' },
      );
    expect(router.navigate).not.toHaveBeenCalled();
    await microtareas();
    expect(abrir).toHaveBeenCalledWith('Se requiere una sesión válida.', 'Cerrar', {
      duration: 6000,
    });
  });
  it('401 del login muestra detail sin redirigir', async () => {
    http.post('/api/auth/login', {}).subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/auth/login')
      .flush({ detail: 'Credenciales inválidas.' }, { status: 401, statusText: 'Unauthorized' });
    expect(router.navigate).not.toHaveBeenCalled();
    await microtareas();
    expect(abrir).toHaveBeenCalledWith('Credenciales inválidas.', 'Cerrar', { duration: 6000 });
  });
  it('403 CAMBIO_PASSWORD_REQUERIDO lleva al cambio', () => {
    http.put('/api/perfil', {}).subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/perfil')
      .flush({ codigo: 'CAMBIO_PASSWORD_REQUERIDO' }, { status: 403, statusText: 'Forbidden' });
    expect(router.navigate).toHaveBeenCalledWith(['/cambiar-password']);
  });
  it('400 conserva errores por campo para el formulario y muestra detail', async () => {
    const error = vi.fn();
    const problema = {
      detail: 'Revise sus datos.',
      errores: [{ campo: 'nombre', mensaje: 'Obligatorio.' }],
    };
    http.post('/api/n/prueba/registro', {}).subscribe({ error });
    peticiones
      .expectOne('/api/n/prueba/registro')
      .flush(problema, { status: 400, statusText: 'Bad Request' });
    expect(error.mock.calls[0][0].error).toEqual(problema);
    await microtareas();
    expect(abrir).toHaveBeenCalledWith(problema.detail, 'Cerrar', { duration: 6000 });
  });
  it.each([403, 409, 422])('muestra detail en snackbar con estado %s', async (status) => {
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/perfil')
      .flush({ detail: 'Respuesta del servidor.' }, { status, statusText: 'Error' });
    await microtareas();
    expect(abrir).toHaveBeenCalledWith('Respuesta del servidor.', 'Cerrar', { duration: 6000 });
  });
  it('el registro por invitación conserva el rechazo por suspensión sin duplicar el aviso global', async () => {
    const error = vi.fn();
    const problema = {
      codigo: 'NEGOCIO_SUSPENDIDO',
      detail: 'El negocio está suspendido y solo admite lecturas del personal.',
    };
    http.post('/api/invitaciones/capacidad-ficticia/registro', {}).subscribe({ error });
    peticiones.expectOne('/api/invitaciones/capacidad-ficticia/registro').flush(problema, {
      status: 409,
      statusText: 'Conflict',
    });
    expect(error.mock.calls[0][0].error).toEqual(problema);
    await microtareas();
    expect(abrir).not.toHaveBeenCalled();
    expect(router.navigate).not.toHaveBeenCalled();
  });
  it('una suspensión llegada con la sesión abierta muestra el aviso fijo, sin snackbar', async () => {
    const negocio = TestBed.inject(NegocioActual);
    negocio.seleccionar('a');
    negocio.cargar().subscribe();
    peticiones
      .expectOne('/api/n/a/sesion')
      .flush({ id: 1, rol: 'ADMIN', rolNegocio: 'PROPIETARIO', debeCambiarPassword: false });
    peticiones.expectOne('/api/n/a/negocio').flush({ slug: 'a', nombre: 'Barbería ficticia A' });
    expect(negocio.estado()?.tipo).toBe('disponible');
    const otro = vi.fn();
    http.put('/api/n/a/configuracion', {}, { context: negocio.contexto() }).subscribe({
      error: otro,
    });
    peticiones
      .expectOne('/api/n/a/configuracion')
      .flush({ codigo: 'CUPO_EXCEDIDO', detail: 'Cupo.' }, { status: 409, statusText: 'Conflict' });
    expect(negocio.estado()?.tipo).toBe('disponible');
    await microtareas();
    expect(abrir).toHaveBeenCalledTimes(1);
    const error = vi.fn();
    http.put('/api/n/a/configuracion', {}, { context: negocio.contexto() }).subscribe({ error });
    peticiones
      .expectOne('/api/n/a/configuracion')
      .flush(
        { codigo: 'NEGOCIO_SUSPENDIDO', detail: 'Suspendida.' },
        { status: 409, statusText: 'Conflict' },
      );
    expect(error.mock.calls[0][0].error.codigo).toBe('NEGOCIO_SUSPENDIDO');
    expect(negocio.estado()?.tipo).toBe('suspendido');
    await microtareas();
    expect(abrir).toHaveBeenCalledTimes(1);
  });
  it.each([500, 503])('oculta detalles técnicos del estado %s', async (status) => {
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/perfil')
      .flush({ detail: 'Detalle técnico que no debe mostrarse.' }, { status, statusText: 'Error' });
    await microtareas();
    expect(abrir).toHaveBeenCalledWith(
      'No pudimos completar la solicitud. Intente nuevamente.',
      'Cerrar',
      { duration: 6000 },
    );
  });
  it('fallo de red muestra el mensaje genérico', async () => {
    http.get('/api/perfil').subscribe({ error: () => undefined });
    peticiones.expectOne('/api/perfil').error(new ProgressEvent('error'));
    await microtareas();
    expect(abrir).toHaveBeenCalledWith(
      'No pudimos completar la solicitud. Intente nuevamente.',
      'Cerrar',
      { duration: 6000 },
    );
  });
  it('un error que la vista muestra junto a la acción no se repite en un snackbar', async () => {
    let mensaje = '';
    http.put('/api/n/a/configuracion', {}).subscribe({
      error: (error) => (mensaje = mostrarErrores(new FormGroup({}), error)),
    });
    peticiones
      .expectOne('/api/n/a/configuracion')
      .flush(
        { codigo: 'CONFLICTO', detail: 'Límite inválido.' },
        { status: 409, statusText: 'Conflict' },
      );
    await microtareas();
    expect(mensaje).toBe('Límite inválido.');
    expect(abrir).not.toHaveBeenCalled();
    // Sin vista que lo presente, el mismo error sí llega al snackbar.
    http.put('/api/n/a/configuracion', {}).subscribe({ error: () => undefined });
    peticiones
      .expectOne('/api/n/a/configuracion')
      .flush(
        { codigo: 'CONFLICTO', detail: 'Límite inválido.' },
        { status: 409, statusText: 'Conflict' },
      );
    await microtareas();
    expect(abrir).toHaveBeenCalledExactlyOnceWith('Límite inválido.', 'Cerrar', { duration: 6000 });
  });
});
