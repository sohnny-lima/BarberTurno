import { NegocioActual } from '../../core/negocio/negocio-actual';
import { HttpErrorResponse } from '@angular/common/http';
import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import {
  catchError,
  EMPTY,
  finalize,
  forkJoin,
  of,
  Subject,
  switchMap,
  takeUntil,
  throwError,
} from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { ClientesApi } from '../../core/api/clientes-api';
import { DisponibilidadApi } from '../../core/api/disponibilidad-api';
import { ReservasApi } from '../../core/api/reservas-api';
import { ServiciosApi } from '../../core/api/servicios-api';
import { SesionService } from '../../core/auth/sesion-service';
import { BarberoDto, ServicioDto } from '../../core/modelos/catalogo';
import { ProblemDetail } from '../../core/modelos/identidad';
import { marcarPresentado } from '../../core/notificaciones/errores-presentados';
import { UsuarioAdminDto } from '../../core/modelos/usuarios';
import { FranjaDto, ReservaDto } from '../../core/modelos/reservas';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { TelonService } from '../../shared/telon';

const CLAVE = 'barberturno.reserva';
// Borra borradores inactivos después de 2 horas; es una caducidad técnica del almacenamiento local del navegador.
const CADUCIDAD_BORRADOR_MS = 2 * 60 * 60 * 1000;
interface SeleccionGuardada {
  slug: string;
  papel: string;
  servicioId: number;
  preferencia: number | null;
  fecha: string;
  inicio: string;
  barberoId: number;
  guardadoEn: number;
}

/** Estado de presentación: las franjas, permisos y políticas proceden del servidor. */
@Injectable()
export class ReservaStore {
  readonly negocio = inject(NegocioActual);
  private readonly origen = this.negocio.ambito()!;
  private readonly telon = inject(TelonService);
  private readonly serviciosApi = inject(ServiciosApi);
  private readonly barberosApi = inject(BarberosApi);
  private readonly clientesApi = inject(ClientesApi);
  private readonly disponibilidadApi = inject(DisponibilidadApi);
  private readonly reservasApi = inject(ReservasApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly sesion = inject(SesionService);
  private readonly inicializaciones = new Subject<number | undefined>();
  private readonly consultas = new Subject<SeleccionGuardada | undefined>();
  readonly servicios = signal<ServicioDto[]>([]);
  readonly barberos = signal<BarberoDto[]>([]);
  readonly servicioId = signal<number | null>(null);
  readonly preferencia = signal<number | null>(null);
  readonly fecha = signal(fechaHoyLima());
  readonly franjas = signal<FranjaDto[]>([]);
  readonly duracionDisponibilidad = signal<number | null>(null);
  readonly franja = signal<FranjaDto | null>(null);
  readonly barberoId = signal<number | null>(null);
  readonly reserva = signal<ReservaDto | null>(null);
  readonly paso = signal(0);
  readonly cliente = signal<UsuarioAdminDto | null>(null);
  readonly asistida = computed(() => this.negocio.rol() === 'ADMIN' && !this.reserva());
  readonly cargando = signal(false);
  /** Verdadero cuando el catálogo de esta inicialización llegó sin error (aunque venga vacío). */
  readonly catalogoListo = signal(false);
  /** Mensaje que produjo el último fallo al consultar las horas libres. */
  private readonly mensajeConsulta = signal<string | null>(null);
  /**
   * El mensaje visible es el de un fallo al consultar las horas libres (no un rechazo al reservar ni
   * otro aviso). Derivado: cualquier mensaje posterior distinto lo desactiva sin depender de cada camino.
   */
  readonly errorConsulta = computed(
    () => !!this.mensaje() && this.mensaje() === this.mensajeConsulta(),
  );
  readonly consultando = signal(false);
  readonly enviando = signal(false);
  readonly necesitaAlta = signal(false);
  readonly mensaje = signal('');
  readonly limiteReservas = signal(false);
  readonly motivo = signal('');
  readonly resultado = signal<ReservaDto | null>(null);
  readonly servicio = computed(() => {
    const reserva = this.reserva();
    return reserva
      ? {
          ...reserva.servicio,
          duracionMin: this.duracionDisponibilidad() ?? reserva.duracionMin,
          precio: reserva.precioRef,
        }
      : (this.servicios().find((s) => s.id === this.servicioId()) ?? null);
  });
  readonly profesional = computed(() => this.barberos().find((b) => b.id === this.barberoId()));
  readonly pasoUnoCompleto = computed(() => !!this.servicio() && !this.cargando());
  readonly pasoDosCompleto = computed(
    () => !!this.franja() && !!this.barberoId() && !this.consultando(),
  );
  readonly puedeConfirmar = computed(
    () =>
      this.pasoDosCompleto() &&
      !this.enviando() &&
      this.negocio.rol() !== 'BARBERO' &&
      (!this.asistida() || !!this.cliente()) &&
      (!this.reserva() || this.reserva()!.permisos.reprogramar) &&
      (!this.reserva() || this.negocio.rol() !== 'ADMIN' || !!this.motivo().trim()),
  );

  constructor() {
    this.negocio.cambios$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.vaciar());
    this.inicializaciones
      .pipe(
        switchMap((id) => {
          this.cargando.set(true);
          this.catalogoListo.set(false);
          this.mensajeConsulta.set(null);
          this.mensaje.set('');
          this.reserva.set(null);
          this.servicioId.set(null);
          this.preferencia.set(null);
          this.cliente.set(null);
          this.paso.set(id === undefined && this.negocio.rol() === 'ADMIN' ? -1 : 0);
          this.fecha.set(fechaHoyLima());
          this.limpiarFranja();
          // Cancela también una consulta pendiente de la selección anterior.
          this.consultas.next(undefined);
          return forkJoin({
            servicios: this.serviciosApi.listar(),
            barberos: this.barberosApi.listar(),
            reserva: id === undefined ? of(null) : this.reservasApi.obtener(id),
          }).pipe(
            // Cancela solo la carga en curso si cambia la barbería; el flujo sigue vivo (V2-DA-93).
            takeUntil(this.negocio.cambios$),
            catchError((error: HttpErrorResponse) => {
              this.mostrarError(error);
              return EMPTY;
            }),
            finalize(() => this.cargando.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(({ servicios, barberos, reserva }) => {
        this.servicios.set(servicios.filter((s) => s.activo));
        this.barberos.set(barberos.filter((b) => b.activo));
        this.reserva.set(reserva);
        this.catalogoListo.set(true);
        if (reserva) {
          this.borrarSeleccion();
          this.servicioId.set(reserva.servicio.id);
          this.preferencia.set(reserva.barbero.id);
          this.fecha.set(fechaHoyLima(0, new Date(reserva.inicio)));
          if (!reserva.permisos.reprogramar) {
            this.mensaje.set(
              'Esta reserva no permite reprogramación. Consulte sus citas o contacte al administrador.',
            );
          }
        } else {
          // El borrador solo lo escribe un visitante (V2-DA-122): tras iniciar sesión se restaura.
          if (this.asistida()) this.borrarSeleccion();
          else this.restaurar();
        }
      });
    this.consultas
      .pipe(
        switchMap((guardada) => {
          this.limpiarFranja();
          const servicioId = this.servicioId();
          if (servicioId === null || this.cargando()) return EMPTY;
          this.consultando.set(true);
          this.mensajeConsulta.set(null);
          return this.disponibilidadApi
            .consultar({
              servicioId,
              fecha: this.fecha(),
              ...(this.preferencia() === null ? {} : { barberoId: this.preferencia()! }),
              ...(this.reserva() ? { excluirReservaId: this.reserva()!.id } : {}),
            })
            .pipe(
              takeUntil(this.negocio.cambios$),
              catchError((error: HttpErrorResponse) => {
                this.mostrarError(error);
                this.mensajeConsulta.set(this.mensaje());
                return EMPTY;
              }),
              finalize(() => this.consultando.set(false)),
              switchMap((datos) => of({ datos, guardada })),
            );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(({ datos, guardada }) => {
        this.duracionDisponibilidad.set(datos.duracionMin);
        this.franjas.set(datos.franjas);
        if (guardada) {
          const franja = datos.franjas.find(
            (f) => f.inicio === guardada.inicio && f.barberoIds.includes(guardada.barberoId),
          );
          if (franja) {
            this.franja.set(franja);
            this.barberoId.set(guardada.barberoId);
            this.paso.set(2);
          } else {
            this.borrarSeleccion();
            this.mensaje.set('La selección guardada ya no está disponible. Elija otra franja.');
            this.paso.set(1);
          }
        }
      });
  }

  inicializar(id?: number) {
    this.inicializaciones.next(id);
  }
  elegirServicio(id: number) {
    if (this.reserva() || this.enviando()) return;
    if (this.servicioId() !== id) this.borrarSeleccion();
    this.servicioId.set(id);
    this.paso.set(0);
    this.consultas.next(undefined);
  }
  elegirPreferencia(id: number | null) {
    if (this.enviando()) return;
    if (this.preferencia() !== id) this.borrarSeleccion();
    this.preferencia.set(id);
    this.paso.set(0);
    this.consultas.next(undefined);
  }
  elegirFecha(fecha: string) {
    if (this.enviando()) return;
    if (this.fecha() !== fecha) this.borrarSeleccion();
    this.fecha.set(fecha);
    this.paso.set(1);
    this.consultas.next(undefined);
  }
  cargarFranjas() {
    this.consultas.next(undefined);
  }
  elegirFranja(franja: FranjaDto) {
    if (this.enviando() || this.consultando() || !this.franjas().includes(franja)) return;
    this.franja.set(franja);
    this.barberoId.set(franja.barberoIds[0] ?? null);
    if (this.barberoId()) {
      this.paso.set(2);
      this.guardarSeleccion();
    }
  }
  elegirBarbero(id: number) {
    if (!this.enviando() && this.franja()?.barberoIds.includes(id)) {
      this.barberoId.set(id);
      if (this.paso() === 2 && !this.reserva() && !this.asistida()) this.guardarSeleccion();
    }
  }
  elegirCliente(cliente: UsuarioAdminDto | null) {
    if (this.enviando()) return;
    this.cliente.set(cliente);
    if (!cliente) this.paso.set(-1);
  }
  irPaso(paso: number) {
    if (this.enviando()) return;
    if (this.asistida() && !this.cliente() && paso !== -1) return;
    if (
      (paso === -1 && this.asistida()) ||
      paso === 0 ||
      (paso === 1 && this.pasoUnoCompleto()) ||
      (paso === 2 && this.pasoUnoCompleto() && this.pasoDosCompleto())
    )
      this.paso.set(paso);
    if (paso === 2 && this.pasoDosCompleto() && !this.reserva() && !this.asistida())
      this.guardarSeleccion();
  }
  confirmar() {
    if (!this.negocio.vigente(this.origen) || !this.puedeConfirmar()) return;
    if (!this.sesion.autenticado()) {
      this.guardarSeleccion();
      void this.router.navigate(['/ingresar'], {
        queryParams: { returnUrl: this.negocio.enlace('reservar') },
      });
      return;
    }
    if (!this.reserva() && !this.asistida() && this.negocio.rol() === null) {
      this.necesitaAlta.set(true);
      this.mensaje.set('');
      return;
    }
    this.necesitaAlta.set(false);
    this.enviarReserva();
  }
  cancelarAlta() {
    if (!this.enviando()) this.necesitaAlta.set(false);
  }
  registrarseYReservar() {
    if (
      !this.negocio.vigente(this.origen) ||
      !this.necesitaAlta() ||
      !this.puedeConfirmar() ||
      this.reserva() ||
      this.asistida()
    )
      return;
    this.enviando.set(true);
    this.mensaje.set('');
    this.limiteReservas.set(false);
    const idInicial = this.sesion.usuario()?.id ?? null;
    const generacionInicial = this.sesion.generacionActual();
    const inicio = this.franja()!.inicio;
    const barberoId = this.barberoId()!;
    this.clientesApi
      .alta()
      .pipe(
        catchError((error: HttpErrorResponse) => {
          const codigo = (error.error as Partial<ProblemDetail> | null)?.codigo;
          if (error.status === 409 && codigo === 'CONFLICTO') {
            marcarPresentado(error);
            return of(null);
          }
          return throwError(() => error);
        }),
        switchMap(() => this.negocio.recargarSesion()),
        switchMap((usuario) => {
          if (!this.negocio.vigente(this.origen)) return EMPTY;
          if (
            usuario.id !== idInicial ||
            this.sesion.generacionActual() !== generacionInicial ||
            this.sesion.usuario()?.id !== idInicial
          ) {
            // limpiar() reinicia el store (cambios$): el aviso se publica después.
            this.sesion.limpiar();
            this.necesitaAlta.set(false);
            this.mensaje.set('Su sesión cambió. Vuelva a iniciar sesión para continuar.');
            return EMPTY;
          }
          if (usuario.rol !== 'CLIENTE') {
            this.necesitaAlta.set(false);
            this.mensaje.set(
              'No podemos registrarle en esta barbería con su cuenta. Comuníquese con la barbería.',
            );
            return EMPTY;
          }
          this.necesitaAlta.set(false);
          return this.crearPeticionReserva(inicio, barberoId).peticion;
        }),
        takeUntil(this.negocio.cambios$),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.enviando.set(false)),
      )
      .subscribe({
        next: (datos) => {
          if (!this.negocio.vigente(this.origen)) return;
          this.completarReserva(datos, null);
        },
        error: (error: HttpErrorResponse) => {
          if (!this.negocio.vigente(this.origen)) return;
          this.procesarErrorReserva(error);
        },
      });
  }
  private enviarReserva(inicio = this.franja()!.inicio, barberoId = this.barberoId()!) {
    if (!this.negocio.vigente(this.origen)) return;
    this.enviando.set(true);
    this.mensaje.set('');
    this.limiteReservas.set(false);
    const { reserva, peticion } = this.crearPeticionReserva(inicio, barberoId);
    peticion
      .pipe(
        takeUntil(this.negocio.cambios$),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.enviando.set(false)),
      )
      .subscribe({
        next: (datos) => this.completarReserva(datos, reserva),
        error: (error: HttpErrorResponse) => this.procesarErrorReserva(error),
      });
  }
  private crearPeticionReserva(inicio: string, barberoId: number) {
    const reserva = this.reserva();
    const peticion = reserva
      ? this.reservasApi.reprogramar(reserva.id, {
          inicio,
          barberoId,
          version: reserva.version,
          ...(this.negocio.rol() === 'ADMIN' ? { motivo: this.motivo().trim() } : {}),
        })
      : this.reservasApi.crear({
          servicioId: this.servicioId()!,
          barberoId,
          inicio,
          ...(this.asistida() ? { clienteId: this.cliente()!.id } : {}),
        });
    return { reserva, peticion };
  }
  private procesarErrorReserva(error: HttpErrorResponse) {
    const codigo = (error.error as Partial<ProblemDetail> | null)?.codigo;
    this.mostrarError(error);
    if (codigo === 'FRANJA_NO_DISPONIBLE' || codigo === 'CLIENTE_CON_RESERVA_SOLAPADA') {
      this.mensaje.set(
        codigo === 'FRANJA_NO_DISPONIBLE'
          ? 'La franja ya no está disponible. Elija otra fecha, hora o profesional.'
          : 'Tiene otra cita en ese intervalo. Elija otra franja.',
      );
      this.paso.set(1);
      this.cargarFranjas();
    }
    this.limiteReservas.set(codigo === 'LIMITE_RESERVAS_ACTIVAS');
  }
  private completarReserva(datos: ReservaDto, reserva: ReservaDto | null) {
    this.borrarSeleccion();
    this.necesitaAlta.set(false);
    this.resultado.set(datos);
    if (this.negocio.rol() === 'CLIENTE')
      this.telon.mostrar(
        datos.estado === 'PENDIENTE'
          ? '¡Solicitud enviada!'
          : reserva
            ? '¡Cita reprogramada!'
            : '¡Cita reservada!',
        true,
      );
    void this.router.navigate(
      [this.negocio.ruta(this.negocio.rol() === 'ADMIN' ? 'agenda' : 'mis-citas')],
      {
        queryParams: this.negocio.papel() === 'CLIENTE' ? { papel: 'cliente' } : {},
        state: { avisoReserva: reserva ? 'Reserva reprogramada.' : 'Reserva creada.' },
      },
    );
  }
  private vaciar() {
    this.catalogoListo.set(false);
    this.mensajeConsulta.set(null);
    this.servicios.set([]);
    this.barberos.set([]);
    this.servicioId.set(null);
    this.preferencia.set(null);
    this.reserva.set(null);
    this.cliente.set(null);
    this.resultado.set(null);
    this.motivo.set('');
    this.mensaje.set('');
    this.necesitaAlta.set(false);
    this.enviando.set(false);
    this.limiteReservas.set(false);
    this.paso.set(0);
    this.fecha.set(fechaHoyLima());
    this.limpiarFranja();
    // Salir a ingresar conserva la selección pública; limpiar identidad borra todas las claves.
    if (this.negocio.slug() && this.negocio.slug() !== this.origen.slug) this.borrarSeleccion();
  }
  private limpiarFranja() {
    this.duracionDisponibilidad.set(null);
    this.franjas.set([]);
    this.franja.set(null);
    this.barberoId.set(null);
  }
  private mostrarError(error: HttpErrorResponse) {
    marcarPresentado(error);
    this.mensajeConsulta.set(null);
    const problema = error.error as Partial<ProblemDetail> | null;
    this.mensaje.set(
      problema?.detail ||
        problema?.title ||
        'No pudimos completar la solicitud. Intente nuevamente.',
    );
  }
  private guardarSeleccion() {
    if (this.reserva() || this.asistida() || this.sesion.autenticado()) {
      this.borrarSeleccion();
      return;
    }
    try {
      const datos: SeleccionGuardada = {
        slug: this.negocio.slug()!,
        papel: this.negocio.papel(),
        servicioId: this.servicioId()!,
        preferencia: this.preferencia(),
        fecha: this.fecha(),
        inicio: this.franja()!.inicio,
        barberoId: this.barberoId()!,
        guardadoEn: Date.now(),
      };
      sessionStorage.setItem(CLAVE, JSON.stringify(datos));
    } catch {
      this.mensaje.set(
        'El navegador no permite conservar la selección. Vuelva a elegirla tras ingresar.',
      );
    }
  }
  private restaurar() {
    try {
      const texto = sessionStorage.getItem(CLAVE);
      if (!texto) return;
      const datos = JSON.parse(texto) as SeleccionGuardada;
      const ahora = Date.now();
      const clavesPermitidas = new Set([
        'slug',
        'papel',
        'servicioId',
        'preferencia',
        'fecha',
        'inicio',
        'barberoId',
        'guardadoEn',
      ]);
      if (
        Object.keys(datos).some((clave) => !clavesPermitidas.has(clave)) ||
        !Number.isInteger(datos.guardadoEn) ||
        datos.guardadoEn > ahora ||
        ahora - datos.guardadoEn > CADUCIDAD_BORRADOR_MS ||
        datos.slug !== this.negocio.slug() ||
        !this.servicios().some((s) => s.id === datos.servicioId) ||
        typeof datos.fecha !== 'string' ||
        datos.fecha < fechaHoyLima() ||
        datos.fecha > fechaHoyLima(this.negocio.parametros()?.horizonteDias ?? 0) ||
        !/^\d{4}-\d{2}-\d{2}$/.test(datos.fecha) ||
        typeof datos.inicio !== 'string' ||
        !Number.isInteger(datos.barberoId) ||
        (datos.preferencia !== null && !this.barberos().some((b) => b.id === datos.preferencia))
      ) {
        this.borrarSeleccion();
        return;
      }
      this.servicioId.set(datos.servicioId);
      this.preferencia.set(datos.preferencia);
      this.fecha.set(datos.fecha);
      this.paso.set(1);
      this.cargarRestaurada(datos);
    } catch {
      this.borrarSeleccion();
    }
  }
  private cargarRestaurada(datos: SeleccionGuardada) {
    // forkJoin publica antes de finalizar: permite la consulta tras cargar el catálogo.
    this.cargando.set(false);
    this.consultas.next(datos);
  }
  private borrarSeleccion() {
    try {
      sessionStorage.removeItem(CLAVE);
    } catch {
      /* Almacenamiento restringido: estado solo en memoria. */
    }
  }
}
