import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { UsuarioSesionDto } from '../modelos/identidad';
import { SesionService } from './sesion-service';
import { prepararNegocio } from '../negocio/negocio-prueba';

const cliente: UsuarioSesionDto = {
  id: 12,
  nombre: 'Cliente ficticio',
  correo: 'sesion@ejemplo.test',
  rol: 'CLIENTE',
  barberoId: null,
  debeCambiarPassword: false,
};
describe('SesionService', () => {
  let sesion: SesionService;
  let http: HttpTestingController;
  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    sesion = TestBed.inject(SesionService);
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    http.verify();
    sessionStorage.clear();
    localStorage.clear();
  });
  function cargar(usuario = cliente) {
    sesion.cargar().subscribe();
    http.expectOne('/api/auth/sesion').flush(usuario);
  }
  it('cargar con 200 publica identidad, autenticado y rol', () => {
    cargar();
    expect(sesion.usuario()).toEqual(cliente);
    expect(sesion.autenticado()).toBe(true);
    expect(sesion.rol()).toBe('CLIENTE');
    expect(sesion.debeCambiarPassword()).toBe(false);
  });
  it('cargar con 401 representa ausencia de sesión sin error', () => {
    cargar();
    const error = vi.fn();
    const next = vi.fn();
    sesion.cargar().subscribe({ next, error });
    http.expectOne('/api/auth/sesion').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(error).not.toHaveBeenCalled();
    expect(next).toHaveBeenCalledWith(null);
    expect(sesion.autenticado()).toBe(false);
    expect(sesion.rol()).toBeNull();
  });
  it('un 401 de arranque sin identidad conserva el borrador y la última barbería (V2-DA-137)', () => {
    sessionStorage.setItem('barberturno.reserva', 'borrador anónimo');
    sessionStorage.setItem('barberturno.otra-clave', 'privada');
    localStorage.setItem('barberturno.ultima-barberia', 'sur');
    sesion.cargar().subscribe();
    http.expectOne('/api/auth/sesion').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sessionStorage.getItem('barberturno.reserva')).toBe('borrador anónimo');
    expect(sessionStorage.getItem('barberturno.otra-clave')).toBeNull();
    expect(localStorage.getItem('barberturno.ultima-barberia')).toBe('sur');
  });
  it('un 401 tras cargar una identidad elimina también el borrador', () => {
    cargar();
    sessionStorage.setItem('barberturno.reserva', 'borrador');
    localStorage.setItem('barberturno.ultima-barberia', 'sur');
    sesion.cargar().subscribe();
    http.expectOne('/api/auth/sesion').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
    expect(localStorage.getItem('barberturno.ultima-barberia')).toBeNull();
  });
  it('logout sin identidad borra el borrador', () => {
    sessionStorage.setItem('barberturno.reserva', 'borrador');
    sesion.logout().subscribe();
    http.expectOne('/api/auth/logout').flush(null);
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
  });
  it('cargar propaga fallos de red', () => {
    const error = vi.fn();
    sesion.cargar().subscribe({ error });
    http.expectOne('/api/auth/sesion').error(new ProgressEvent('error'));
    expect(error).toHaveBeenCalled();
  });
  it('login correcto envía el DTO y abre la sesión', () => {
    const datos = { correo: cliente.correo, password: 'Ficticia12345' };
    sesion.login(datos).subscribe();
    const peticion = http.expectOne('/api/auth/login');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual(datos);
    peticion.flush(cliente);
    expect(sesion.usuario()).toEqual(cliente);
    expect(sesion.inicio()).toBe('/negocios');
  });
  it('login incorrecto propaga el error sin autenticar', () => {
    const error = vi.fn();
    sesion.login({ correo: cliente.correo, password: 'incorrecta' }).subscribe({ error });
    http.expectOne('/api/auth/login').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(error).toHaveBeenCalled();
    expect(sesion.autenticado()).toBe(false);
  });
  it.each(['NO_AUTENTICADO', 'CREDENCIALES_INVALIDAS'])(
    'login con 401 %s propaga el error sin logout ni reintento',
    (codigo) => {
      const error = vi.fn();
      sesion.login({ correo: cliente.correo, password: 'Temporal1234' }).subscribe({ error });
      http
        .expectOne('/api/auth/login')
        .flush({ codigo }, { status: 401, statusText: 'Unauthorized' });
      http.expectNone('/api/auth/logout');
      http.expectNone('/api/auth/login');
      expect(error).toHaveBeenCalledTimes(1);
      expect(error.mock.calls[0][0].error.codigo).toBe(codigo);
      expect(sesion.autenticado()).toBe(false);
    },
  );
  it('registrar abre la sesión con el DTO devuelto', () => {
    prepararNegocio();
    const datos = {
      nombre: cliente.nombre,
      correo: cliente.correo,
      telefono: '999000000',
      password: 'Ficticia12345',
      aceptaPrivacidad: true,
    };
    sesion.registrar(datos).subscribe();
    const peticion = http.expectOne('/api/n/prueba/registro');
    expect(peticion.request.body).toEqual(datos);
    peticion.flush(cliente, { status: 201, statusText: 'Created' });
    expect(sesion.usuario()).toEqual(cliente);
  });
  it('otra identidad limpia barbería y todas las claves propias de ambos almacenes', () => {
    cargar();
    prepararNegocio();
    for (const almacen of [sessionStorage, localStorage]) {
      almacen.setItem('barberturno.reserva', 'anterior');
      almacen.setItem('barberturno.futura', 'anterior');
      almacen.setItem('otra-app', 'conservar');
    }
    sesion.login({ correo: 'otra@ejemplo.test', password: 'Ficticia12345' }).subscribe();
    http.expectOne('/api/auth/login').flush({ ...cliente, id: 99, correo: 'otra@ejemplo.test' });
    expect(sesion.usuario()?.id).toBe(99);
    for (const almacen of [sessionStorage, localStorage]) {
      expect(almacen.getItem('barberturno.reserva')).toBeNull();
      expect(almacen.getItem('barberturno.futura')).toBeNull();
      expect(almacen.getItem('otra-app')).toBe('conservar');
      almacen.removeItem('otra-app');
    }
  });
  it('una carga anterior a la salida no puede repoblar la identidad', () => {
    cargar();
    sesion.cargar().subscribe();
    const pendiente = http.expectOne('/api/auth/sesion');
    sesion.logout().subscribe();
    http.expectOne('/api/auth/logout').flush(null);
    pendiente.flush(cliente);
    expect(sesion.usuario()).toBeNull();
  });
  it('el primer ingreso conserva la selección pública, sin reutilizar otra identidad', () => {
    sessionStorage.setItem('barberturno.reserva', 'selección pública');
    sesion.login({ correo: cliente.correo, password: 'Ficticia12345' }).subscribe();
    http.expectOne('/api/auth/login').flush(cliente);
    expect(sessionStorage.getItem('barberturno.reserva')).toBe('selección pública');
    sesion.limpiar();
  });
  it('logout borra las señales al completar el servidor', () => {
    cargar();
    sessionStorage.setItem('barberturno.reserva', 'borrador');
    sesion.logout().subscribe();
    const peticion = http.expectOne('/api/auth/logout');
    expect(peticion.request.method).toBe('POST');
    peticion.flush(null, { status: 204, statusText: 'No Content' });
    expect(sesion.usuario()).toBeNull();
    expect(sesion.debeCambiarPassword()).toBe(false);
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
  });
  it('logout entrega el resultado después de cerrar el historial de la cuenta', async () => {
    cargar();
    let terminar!: () => void;
    const cierre = new Promise<void>((resolver) => {
      terminar = resolver;
    });
    const retirar = sesion.registrarLimpieza(() => cierre);
    const siguiente = vi.fn();
    sesion.logout().subscribe(siguiente);
    http.expectOne('/api/auth/logout').flush(null);
    expect(sesion.usuario()).toBeNull();
    expect(siguiente).not.toHaveBeenCalled();
    terminar();
    await sesion.esperarLimpieza();
    expect(siguiente).toHaveBeenCalledTimes(1);
    retirar();
  });
  it('logout fallido permite reintentar con la sesión conservada', () => {
    cargar();
    sesion.logout().subscribe({ error: () => undefined });
    http.expectOne('/api/auth/logout').flush({}, { status: 500, statusText: 'Error' });
    expect(sesion.usuario()).toEqual(cliente);
  });
  it('cambiarPassword usa PUT y recarga la identidad de la cookie nueva', () => {
    cargar({ ...cliente, rol: 'BARBERO', debeCambiarPassword: true });
    expect(sesion.inicio()).toBe('/cambiar-password');
    const datos = { passwordActual: 'Temporal12345', passwordNueva: 'Nueva123456' };
    sesion.cambiarPassword(datos).subscribe();
    const peticion = http.expectOne('/api/auth/password');
    expect(peticion.request.method).toBe('PUT');
    expect(peticion.request.body).toEqual(datos);
    peticion.flush(null, { status: 204, statusText: 'No Content' });
    http.expectOne('/api/auth/sesion').flush({ ...cliente, rol: 'BARBERO' });
    expect(sesion.debeCambiarPassword()).toBe(false);
    expect(sesion.inicio()).toBe('/negocios');
  });
});
