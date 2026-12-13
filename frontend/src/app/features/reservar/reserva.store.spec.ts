import { TelonService } from '../../shared/telon';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { prepararNegocio } from '../../core/negocio/negocio-prueba';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { SesionService } from '../../core/auth/sesion-service';
import { Rol } from '../../core/modelos/identidad';
import { ReservaDto } from '../../core/modelos/reservas';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { ReservaStore } from './reserva.store';

export const servicioPrueba = {
  id: 1,
  nombre: 'Corte',
  descripcion: 'Clásico',
  duracionMin: 30,
  precio: 25,
  activo: true,
};
export const barberosPrueba = [
  { id: 2, nombre: 'Ficticio A', especialidad: 'Corte', activo: true },
  { id: 3, nombre: 'Ficticio B', especialidad: 'Corte', activo: true },
];
export const franjaPrueba = {
  inicio: fechaHoyLima(1) + 'T10:00:00-05:00',
  fin: fechaHoyLima(1) + 'T10:30:00-05:00',
  barberoIds: [2, 3],
};
export const reservaPrueba: ReservaDto = {
  id: 7,
  codigo: 'BT-7',
  cliente: { id: 9, fichaId: 9, nombre: 'Cliente ficticio' },
  servicio: { id: 1, nombre: 'Corte original' },
  barbero: { id: 2, nombre: 'Ficticio A' },
  inicio: franjaPrueba.inicio,
  fin: franjaPrueba.fin,
  duracionMin: 40,
  precioRef: 22,
  estado: 'CONFIRMADA',
  version: 4,
  permisos: { reprogramar: true, cancelar: true, transiciones: [] },
};

describe('Store de reserva guiada', () => {
  let http: HttpTestingController;
  let store: ReservaStore;
  const router = { navigate: vi.fn().mockResolvedValue(true) };
  beforeEach(() => {
    sessionStorage.clear();
    router.navigate.mockClear();
    TestBed.configureTestingModule({
      providers: [
        ReservaStore,
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Router, useValue: router },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    prepararNegocio();
    store = TestBed.inject(ReservaStore);
  });
  afterEach(() => {
    http.verify();
    sessionStorage.clear();
    vi.restoreAllMocks();
  });
  function catalogos() {
    http
      .expectOne('/api/n/prueba/servicios?incluirInactivos=false')
      .flush([servicioPrueba, { ...servicioPrueba, id: 10, activo: false }]);
    http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush(barberosPrueba);
  }
  function sesion(rol: Rol = 'CLIENTE', rolNegocio: Rol | null = rol) {
    TestBed.inject(SesionService).cargar().subscribe();
    http.expectOne('/api/auth/sesion').flush({
      id: 9,
      nombre: 'Ficticio',
      correo: 't26@ejemplo.test',
      rol,
      debeCambiarPassword: false,
    });
    const usuario = TestBed.inject(SesionService).usuario();
    TestBed.inject(NegocioActual).actualizarSesion(
      usuario ? { ...usuario, rol: rolNegocio } : null,
    );
  }
  function franjas(duracionMin = 30) {
    const r = http.expectOne((r) => r.url === '/api/n/prueba/disponibilidad');
    r.flush({
      servicioId: 1,
      fecha: store.fecha(),
      duracionMin,
      franjas: [{ ...franjaPrueba, fin: fechaHoyLima(1) + 'T10:' + duracionMin + ':00-05:00' }],
    });
    return r.request;
  }
  function seleccion() {
    store.inicializar();
    catalogos();
    store.elegirServicio(1);
    franjas();
    store.elegirFecha(fechaHoyLima(1));
    franjas();
    store.irPaso(1);
    store.elegirFranja(store.franjas()[0]);
  }
  it.each(['slug', 'papel'] as const)(
    'vacía el store y solo borra el borrador al cambiar de barbería (cambio %s)',
    (cambio) => {
      seleccion();
      store.cliente.set({
        id: 9,
        nombre: 'Ficticio',
        correo: 'reserva@ejemplo.test',
        telefono: null,
        rol: 'CLIENTE',
        activo: true,
        debeCambiarPassword: false,
      });
      store.motivo.set('Motivo anterior');
      store.resultado.set(reservaPrueba);
      store.reserva.set(reservaPrueba);
      sessionStorage.setItem('barberturno.reserva', 'selección anterior');
      TestBed.inject(NegocioActual).seleccionar(
        cambio === 'slug' ? 'sur' : 'prueba',
        cambio === 'papel' ? 'CLIENTE' : 'PERSONAL',
      );
      expect(store.servicios()).toEqual([]);
      expect(store.barberos()).toEqual([]);
      expect(store.servicioId()).toBeNull();
      expect(store.preferencia()).toBeNull();
      expect(store.franjas()).toEqual([]);
      expect(store.franja()).toBeNull();
      expect(store.barberoId()).toBeNull();
      expect(store.cliente()).toBeNull();
      expect(store.reserva()).toBeNull();
      expect(store.resultado()).toBeNull();
      expect(store.motivo()).toBe('');
      expect(store.paso()).toBe(0);
      expect(sessionStorage.getItem('barberturno.reserva')).toBe(
        cambio === 'slug' ? null : 'selección anterior',
      );
      store.confirmar();
      http.expectNone((r) => r.method === 'POST');
    },
  );
  it('bloquea avanzar sin selección y recorre tres pasos con el primer profesional por defecto', () => {
    store.irPaso(2);
    expect(store.paso()).toBe(0);
    seleccion();
    expect(store.paso()).toBe(2);
    expect(store.barberoId()).toBe(2);
    store.elegirBarbero(3);
    expect(store.barberoId()).toBe(3);
    store.elegirBarbero(99);
    expect(store.barberoId()).toBe(3);
  });
  it('sin preferencia omite barberoId y muestra los profesionales de cada franja', () => {
    store.inicializar();
    catalogos();
    store.elegirServicio(1);
    expect(franjas().params.has('barberoId')).toBe(false);
    store.elegirPreferencia(3);
    expect(franjas().params.get('barberoId')).toBe('3');
    store.elegirPreferencia(null);
    expect(franjas().params.has('barberoId')).toBe(false);
    expect(store.franjas()[0].barberoIds).toEqual([2, 3]);
  });
  it('cambiar servicio, fecha o preferencia descarta la franja anterior', () => {
    seleccion();
    store.elegirFecha(fechaHoyLima(2));
    expect(store.franja()).toBeNull();
    expect(store.paso()).toBe(1);
    franjas();
    store.elegirFranja(store.franjas()[0]);
    store.elegirPreferencia(2);
    expect(store.franja()).toBeNull();
    expect(store.paso()).toBe(0);
    franjas();
  });
  it('cambiar servicio tras guardar borra el borrador', () => {
    seleccion();
    expect(sessionStorage.getItem('barberturno.reserva')).not.toBeNull();
    store.elegirServicio(10);
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
    http
      .expectOne((r) => r.url === '/api/n/prueba/disponibilidad')
      .flush({
        duracionMin: 30,
        franjas: [],
      });
  });
  it('tras cambiar de barbería y volver, el store sigue cargando y consultando franjas', () => {
    // Regresión de V2-18: cancelar al cambiar de barbería no debe completar los flujos del store.
    const negocio = TestBed.inject(NegocioActual);
    negocio.seleccionar('sur', 'PERSONAL');
    negocio.seleccionar('prueba', 'PERSONAL');
    store.inicializar();
    catalogos();
    store.elegirServicio(1);
    franjas();
    expect(store.franjas()).toHaveLength(1);
  });
  it('cancela consultas antiguas para evitar publicar franjas de otra fecha', () => {
    store.inicializar();
    catalogos();
    store.elegirServicio(1);
    const anterior = http.expectOne((r) => r.url === '/api/n/prueba/disponibilidad');
    store.elegirFecha(fechaHoyLima(2));
    expect(anterior.cancelled).toBe(true);
    franjas();
    expect(store.consultando()).toBe(false);
  });
  it('guarda solo la selección, vuelve del login al paso 3 y revalida sin borrarla', () => {
    seleccion();
    store.elegirBarbero(3);
    store.confirmar();
    expect(router.navigate).toHaveBeenCalledWith(['/ingresar'], {
      queryParams: { returnUrl: '/n/prueba/reservar' },
    });
    const guardada = sessionStorage.getItem('barberturno.reserva')!;
    const datos = JSON.parse(guardada);
    expect(Object.keys(datos).sort()).toEqual([
      'barberoId',
      'fecha',
      'guardadoEn',
      'inicio',
      'papel',
      'preferencia',
      'servicioId',
      'slug',
    ]);
    expect(datos).not.toHaveProperty('cliente');
    expect(datos).not.toHaveProperty('correo');
    expect(datos).not.toHaveProperty('motivo');
    expect(datos).not.toHaveProperty('nombre');
    expect(guardada).not.toContain('nombre');
    expect(guardada).not.toContain('correo');
    expect(guardada).not.toContain('motivo');
    sesion();
    store.inicializar();
    catalogos();
    expect(store.paso()).toBe(1);
    franjas();
    expect(store.paso()).toBe(2);
    expect(store.barberoId()).toBe(3);
    expect(sessionStorage.getItem('barberturno.reserva')).not.toBeNull();
  });
  it('recargar en la revisión restaura el servicio, profesional y horario', () => {
    seleccion();
    const guardada = sessionStorage.getItem('barberturno.reserva');
    expect(guardada).not.toBeNull();
    store.inicializar();
    catalogos();
    franjas();
    expect(store.paso()).toBe(2);
    expect(store.servicioId()).toBe(1);
    expect(store.barberoId()).toBe(2);
    expect(store.franja()?.inicio).toBe(franjaPrueba.inicio);
    expect(sessionStorage.getItem('barberturno.reserva')).toBe(guardada);
  });
  it('la selección guardada como visitante se restaura tras iniciar sesión', () => {
    seleccion();
    store.confirmar();
    const guardada = sessionStorage.getItem('barberturno.reserva');
    expect(guardada).not.toBeNull();
    sesion('CLIENTE');
    store.inicializar();
    catalogos();
    franjas();
    expect(store.paso()).toBe(2);
    expect(store.franja()?.inicio).toBe(franjaPrueba.inicio);
    expect(store.barberoId()).toBe(2);
  });
  it('borrador caducado por más de 2 horas se descarta sin consultar disponibilidad', () => {
    sessionStorage.setItem(
      'barberturno.reserva',
      JSON.stringify({
        slug: 'prueba',
        papel: 'PERSONAL',
        servicioId: 1,
        preferencia: null,
        fecha: fechaHoyLima(1),
        inicio: franjaPrueba.inicio,
        barberoId: 2,
        guardadoEn: Date.now() - 2 * 60 * 60 * 1000 - 1,
      }),
    );
    store.inicializar();
    catalogos();
    expect(store.paso()).toBe(0);
    http.expectNone((r) => r.url === '/api/n/prueba/disponibilidad');
  });
  it('borrador sin guardadoEn se descarta sin consultar disponibilidad', () => {
    sessionStorage.setItem(
      'barberturno.reserva',
      JSON.stringify({
        slug: 'prueba',
        papel: 'PERSONAL',
        servicioId: 1,
        preferencia: null,
        fecha: fechaHoyLima(1),
        inicio: franjaPrueba.inicio,
        barberoId: 2,
      }),
    );
    store.inicializar();
    catalogos();
    expect(store.paso()).toBe(0);
    http.expectNone((r) => r.url === '/api/n/prueba/disponibilidad');
  });
  it('si la selección guardada se ocupó, vuelve al paso 2', () => {
    seleccion();
    store.confirmar();
    store.inicializar();
    catalogos();
    http.expectOne((r) => r.url === '/api/n/prueba/disponibilidad').flush({ franjas: [] });
    expect(store.paso()).toBe(1);
    expect(store.franja()).toBeNull();
    expect(store.mensaje()).toContain('ya no está disponible');
  });
  it.each(['{}', '{', '{"servicioId":999}', 'null'])('tolera selección corrupta %s', (texto) => {
    sessionStorage.setItem('barberturno.reserva', texto);
    store.inicializar();
    catalogos();
    expect(store.paso()).toBe(0);
    http.expectNone((r) => r.url === '/api/n/prueba/disponibilidad');
  });
  it('tolera sessionStorage inaccesible y permite ingresar', () => {
    seleccion();
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('No permitido');
    });
    store.confirmar();
    expect(router.navigate).toHaveBeenCalled();
    expect(store.mensaje()).toContain('no permite conservar');
  });
  it('con sesión no escribe el borrador de reserva', () => {
    sesion('CLIENTE', null);
    sessionStorage.setItem('barberturno.reserva', '{"borrador":"autenticado"}');
    store.inicializar();
    catalogos();
    store.elegirServicio(1);
    franjas();
    store.elegirFecha(fechaHoyLima(1));
    franjas();
    store.irPaso(1);
    store.elegirFranja(store.franjas()[0]);
    store.confirmar();
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
  });
  it('Ahora no cierra la tarjeta y no ejecuta el alta ni la reserva', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    expect(store.necesitaAlta()).toBe(true);
    store.cancelarAlta();
    expect(store.necesitaAlta()).toBe(false);
    http.expectNone((r) => r.method === 'POST');
  });
  it('alta 201 recarga la sesión, crea la reserva y navega a Mis citas', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    const alta = http.expectOne('/api/n/prueba/clientes/alta');
    expect(alta.request.body).toBeNull();
    alta.flush(
      { id: 9, nombre: 'Ficticio', correo: 'prueba@ejemplo.test' },
      { status: 201, statusText: 'Created' },
    );
    http.expectOne('/api/n/prueba/sesion').flush({
      id: 9,
      nombre: 'Ficticio',
      correo: 'prueba@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    const reserva = http.expectOne('/api/n/prueba/reservas');
    expect(reserva.request.body).toEqual({
      servicioId: 1,
      barberoId: 2,
      inicio: franjaPrueba.inicio,
    });
    reserva.flush(reservaPrueba);
    expect(store.enviando()).toBe(false);
    expect(store.necesitaAlta()).toBe(false);
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
    expect(router.navigate).toHaveBeenCalledWith(['/n/prueba/mis-citas'], {
      queryParams: {},
      state: { avisoReserva: 'Reserva creada.' },
    });
  });
  it('alta aborta si la recarga devuelve otra cuenta', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    http
      .expectOne('/api/n/prueba/clientes/alta')
      .flush(
        { id: 9, nombre: 'Ficticio', correo: 'prueba@ejemplo.test' },
        { status: 201, statusText: 'Created' },
      );
    http.expectOne('/api/n/prueba/sesion').flush({
      id: 99,
      nombre: 'Otra cuenta',
      correo: 'otra@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    expect(store.necesitaAlta()).toBe(false);
    expect(store.mensaje()).toBe('Su sesión cambió. Vuelva a iniciar sesión para continuar.');
    expect(TestBed.inject(SesionService).usuario()).toBeNull();
    http.expectNone('/api/n/prueba/reservas');
  });
  it('alta aborta si otra cuenta inicia sesión entre la recarga y la reserva', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    http
      .expectOne('/api/n/prueba/clientes/alta')
      .flush(
        { id: 9, nombre: 'Ficticio', correo: 'prueba@ejemplo.test' },
        { status: 201, statusText: 'Created' },
      );
    const recarga = http.expectOne('/api/n/prueba/sesion');
    TestBed.inject(SesionService)
      .login({ correo: 'otra@ejemplo.test', password: 'Ficticia12345' })
      .subscribe();
    http.expectOne('/api/auth/login').flush({
      id: 99,
      nombre: 'Otra cuenta',
      correo: 'otra@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    // El cambio de cuenta reinicia la barbería: la recarga en curso se cancela y no se reserva.
    expect(recarga.cancelled).toBe(true);
    expect(store.necesitaAlta()).toBe(false);
    expect(store.enviando()).toBe(false);
    http.expectNone('/api/n/prueba/reservas');
  });
  it('alta 409 con rol CLIENTE continúa a la reserva', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    http
      .expectOne('/api/n/prueba/clientes/alta')
      .flush({ codigo: 'CONFLICTO' }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/n/prueba/sesion').flush({
      id: 9,
      nombre: 'Ficticio',
      correo: 'prueba@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    http.expectOne('/api/n/prueba/reservas').flush(reservaPrueba);
    expect(store.mensaje()).toBe('');
  });
  it('alta 409 con rol nulo informa que no puede registrarse y no reserva', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    http
      .expectOne('/api/n/prueba/clientes/alta')
      .flush({ codigo: 'CONFLICTO' }, { status: 409, statusText: 'Conflict' });
    http.expectOne('/api/n/prueba/sesion').flush({
      id: 9,
      nombre: 'Ficticio',
      correo: 'prueba@ejemplo.test',
      rol: null,
      debeCambiarPassword: false,
    });
    expect(store.mensaje()).toContain('No podemos registrarle en esta barbería');
    expect(store.necesitaAlta()).toBe(false);
    http.expectNone('/api/n/prueba/reservas');
  });
  it('un doble clic en Registrarme y reservar no duplica el alta', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    store.registrarseYReservar();
    http.expectOne('/api/n/prueba/clientes/alta');
    http.expectNone((r) => r.method === 'POST' && r.url.endsWith('/reservas'));
  });
  it('cambiar de barbería cancela el alta pendiente y descarta su respuesta', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    const alta = http.expectOne('/api/n/prueba/clientes/alta');
    TestBed.inject(NegocioActual).seleccionar('sur');
    expect(alta.cancelled).toBe(true);
    expect(store.enviando()).toBe(false);
    expect(store.necesitaAlta()).toBe(false);
    http.expectNone((r) => r.url.startsWith('/api/n/prueba/'));
  });
  it('alta seguida de FRANJA_NO_DISPONIBLE recarga franjas y vuelve al paso horario', () => {
    seleccion();
    sesion('CLIENTE', null);
    store.confirmar();
    store.registrarseYReservar();
    http
      .expectOne('/api/n/prueba/clientes/alta')
      .flush(
        { id: 9, nombre: 'Ficticio', correo: 'prueba@ejemplo.test' },
        { status: 201, statusText: 'Created' },
      );
    http.expectOne('/api/n/prueba/sesion').flush({
      id: 9,
      nombre: 'Ficticio',
      correo: 'prueba@ejemplo.test',
      rol: 'CLIENTE',
      debeCambiarPassword: false,
    });
    http
      .expectOne('/api/n/prueba/reservas')
      .flush(
        { codigo: 'FRANJA_NO_DISPONIBLE', detail: 'La franja cambió.' },
        { status: 409, statusText: 'Conflict' },
      );
    expect(store.paso()).toBe(1);
    expect(store.mensaje()).toContain('La franja ya no está disponible');
    const consulta = http.expectOne((r) => r.url === '/api/n/prueba/disponibilidad');
    expect(consulta.request.params.get('servicioId')).toBe('1');
    consulta.flush({
      servicioId: 1,
      fecha: store.fecha(),
      duracionMin: 30,
      franjas: [],
    });
    expect(store.enviando()).toBe(false);
    expect(store.consultando()).toBe(false);
  });
  it.each(['FRANJA_NO_DISPONIBLE', 'CLIENTE_CON_RESERVA_SOLAPADA'])(
    '409 %s recarga y vuelve al paso 2',
    (codigo) => {
      seleccion();
      sesion();
      store.confirmar();
      const r = http.expectOne('/api/n/prueba/reservas');
      expect(r.request.body).toEqual({ servicioId: 1, barberoId: 2, inicio: franjaPrueba.inicio });
      r.flush(
        { codigo, detail: 'Conflicto del servidor' },
        { status: 409, statusText: 'Conflict' },
      );
      expect(store.paso()).toBe(1);
      expect(store.franja()).toBeNull();
      expect(store.consultando()).toBe(true);
      franjas();
      expect(store.enviando()).toBe(false);
      expect(store.mensaje()).not.toBe('');
      // Es un rechazo de la reserva, no un fallo al consultar horas: sin «revise su conexión».
      expect(store.errorConsulta()).toBe(false);
    },
  );
  it('reinicializar tras un fallo de consulta limpia el indicador', () => {
    seleccion();
    store.cargarFranjas();
    http
      .expectOne((r) => r.url === '/api/n/prueba/disponibilidad')
      .flush({ detail: 'Servicio no disponible' }, { status: 503, statusText: 'Unavailable' });
    expect(store.errorConsulta()).toBe(true);
    store.inicializar();
    expect(store.errorConsulta()).toBe(false);
    catalogos();
    // La selección restaurada puede volver a consultar horas: se responde para cerrar la prueba.
    http
      .match((r) => r.url === '/api/n/prueba/disponibilidad')
      .forEach((r) => r.flush({ duracionMin: 30, franjas: [] }));
  });
  it('un fallo al consultar las horas sí se marca como error de consulta', () => {
    seleccion();
    store.cargarFranjas();
    http
      .expectOne((r) => r.url === '/api/n/prueba/disponibilidad')
      .flush({ detail: 'Servicio no disponible' }, { status: 503, statusText: 'Unavailable' });
    expect(store.errorConsulta()).toBe(true);
    expect(store.mensaje()).toBe('Servicio no disponible');
    // Cualquier otro mensaje posterior (p. ej., referencia de reprogramación inválida) no hereda el indicador.
    store.mensaje.set('La referencia de la reserva no es válida.');
    expect(store.errorConsulta()).toBe(false);
  });
  it('el límite activo presenta el detalle y habilita el enlace a Mis citas', () => {
    seleccion();
    sesion();
    store.confirmar();
    http
      .expectOne('/api/n/prueba/reservas')
      .flush(
        { codigo: 'LIMITE_RESERVAS_ACTIVAS', detail: 'Tiene tres reservas activas.' },
        { status: 422, statusText: 'Unprocessable Content' },
      );
    expect(store.limiteReservas()).toBe(true);
    expect(store.mensaje()).toBe('Tiene tres reservas activas.');
  });
  it('otros códigos conservan ProblemDetail y permiten corregir sin reconsultar', () => {
    seleccion();
    sesion();
    store.confirmar();
    http
      .expectOne('/api/n/prueba/reservas')
      .flush(
        { codigo: 'INICIO_EN_PASADO', detail: 'El inicio ya pasó.' },
        { status: 422, statusText: 'Unprocessable Content' },
      );
    expect(store.mensaje()).toBe('El inicio ya pasó.');
    expect(store.paso()).toBe(2);
  });
  it('solo envía una petición y tras éxito navega a Mis citas', () => {
    seleccion();
    sesion();
    store.confirmar();
    store.confirmar();
    expect(store.enviando()).toBe(true);
    expect(store.puedeConfirmar()).toBe(false);
    http.expectOne('/api/n/prueba/reservas').flush(reservaPrueba);
    expect(store.enviando()).toBe(false);
    expect(router.navigate).toHaveBeenCalledWith(['/n/prueba/mis-citas'], {
      queryParams: {},
      state: { avisoReserva: 'Reserva creada.' },
    });
  });
  it('BARBERO explora pero no envía reservas', () => {
    seleccion();
    sesion('BARBERO');
    store.confirmar();
    expect(store.puedeConfirmar()).toBe(false);
    http.expectNone('/api/n/prueba/reservas');
  });
  function reprogramar(permitida = true) {
    store.inicializar(7);
    catalogos();
    http
      .expectOne('/api/n/prueba/reservas/7')
      .flush({ ...reservaPrueba, permisos: { ...reservaPrueba.permisos, reprogramar: permitida } });
    store.elegirServicio(10);
    expect(store.servicioId()).toBe(1);
    store.cargarFranjas();
    const solicitud = franjas(40);
    expect(solicitud.params.get('excluirReservaId')).toBe('7');
    store.elegirFranja(store.franjas()[0]);
  }
  it('reprogramación conserva referencias y envía endpoint, barbero y versión correctos', () => {
    sesion();
    reprogramar();
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
    expect(store.servicio()?.precio).toBe(22);
    expect(store.servicio()?.duracionMin).toBe(40);
    store.confirmar();
    const r = http.expectOne('/api/n/prueba/reservas/7/reprogramacion');
    expect(r.request.method).toBe('POST');
    expect(r.request.body).toEqual({ inicio: franjaPrueba.inicio, barberoId: 2, version: 4 });
    r.flush(reservaPrueba);
  });
  it.each([true, false])(
    'usa la respuesta de reprogramación con catálogo activo=%s y duración distinta',
    (activo) => {
      sesion();
      store.inicializar(7);
      http
        .expectOne('/api/n/prueba/servicios?incluirInactivos=false')
        .flush([{ ...servicioPrueba, duracionMin: 60, precio: 99, activo }]);
      http.expectOne('/api/n/prueba/barberos?incluirInactivos=false').flush(barberosPrueba);
      http.expectOne('/api/n/prueba/reservas/7').flush(reservaPrueba);
      store.cargarFranjas();
      const consulta = http.expectOne((r) => r.url === '/api/n/prueba/disponibilidad');
      expect(consulta.request.params.get('servicioId')).toBe('1');
      expect(consulta.request.params.get('excluirReservaId')).toBe('7');
      const franja = { ...franjaPrueba, fin: fechaHoyLima(1) + 'T10:40:00-05:00' };
      consulta.flush({ servicioId: 1, fecha: store.fecha(), duracionMin: 40, franjas: [franja] });
      expect(store.duracionDisponibilidad()).toBe(40);
      expect(store.servicio()?.duracionMin).toBe(40);
      expect(store.servicio()?.precio).toBe(22);
      expect(store.franjas()).toEqual([franja]);
      store.elegirFranja(store.franjas()[0]);
      expect(store.franja()?.fin).toBe(franja.fin);
      store.confirmar();
      const envio = http.expectOne('/api/n/prueba/reservas/7/reprogramacion');
      expect(envio.request.body).toEqual({ inicio: franja.inicio, barberoId: 2, version: 4 });
      envio.flush(reservaPrueba);
    },
  );
  it('ADMIN requiere motivo de experiencia de usuario y lo envía en reprogramación', () => {
    sesion('ADMIN');
    reprogramar();
    store.confirmar();
    http.expectNone('/api/n/prueba/reservas/7/reprogramacion');
    store.motivo.set('  Ajuste solicitado por cliente  ');
    store.confirmar();
    const r = http.expectOne('/api/n/prueba/reservas/7/reprogramacion');
    expect(r.request.body.motivo).toBe('Ajuste solicitado por cliente');
    r.flush(reservaPrueba);
  });
  it('respeta permisos del servidor sin calcular la regla temporal en frontend', () => {
    sesion();
    reprogramar(false);
    store.confirmar();
    expect(store.puedeConfirmar()).toBe(false);
    http.expectNone('/api/n/prueba/reservas/7/reprogramacion');
  });
  it('404 de detalle se muestra sin simular reserva', () => {
    store.inicializar(7);
    catalogos();
    http
      .expectOne('/api/n/prueba/reservas/7')
      .flush({ detail: 'Reserva no encontrada.' }, { status: 404, statusText: 'Not Found' });
    expect(store.reserva()).toBeNull();
    expect(store.mensaje()).toBe('Reserva no encontrada.');
  });
  it('ADMIN envía el cliente seleccionado y no confirma sin selección ni persiste identidad', () => {
    sesion('ADMIN');
    seleccion();
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
    expect(store.puedeConfirmar()).toBe(false);
    store.confirmar();
    http.expectNone('/api/n/prueba/reservas');
    store.elegirCliente({
      id: 77,
      nombre: 'Asistido ficticio',
      correo: 'asistido@ejemplo.test',
      telefono: null,
      rol: 'CLIENTE',
      activo: true,
      debeCambiarPassword: false,
    });
    expect(store.puedeConfirmar()).toBe(true);
    store.confirmar();
    store.confirmar();
    const req = http.expectOne('/api/n/prueba/reservas');
    expect(req.request.body.clienteId).toBe(77);
    expect(req.request.body.servicioId).toBe(1);
    req.flush(reservaPrueba);
    expect(sessionStorage.getItem('barberturno.reserva')).toBeNull();
  });
  it.each([
    ['CLIENTE', 'CONFIRMADA', '¡Cita reservada!'],
    ['CLIENTE', 'PENDIENTE', '¡Solicitud enviada!'],
    ['ADMIN', 'CONFIRMADA', null],
  ] as const)('tras reservar como %s en estado %s el telón muestra %s', (rol, estado, texto) => {
    const telon = vi.spyOn(TestBed.inject(TelonService), 'mostrar');
    seleccion();
    sesion(rol);
    if (rol === 'ADMIN') store.cliente.set({ id: 9, nombre: 'Cliente ficticio' } as never);
    store.confirmar();
    http.expectOne('/api/n/prueba/reservas').flush({ ...reservaPrueba, estado });
    if (texto) expect(telon).toHaveBeenCalledExactlyOnceWith(texto, true);
    else expect(telon).not.toHaveBeenCalled();
  });
});
