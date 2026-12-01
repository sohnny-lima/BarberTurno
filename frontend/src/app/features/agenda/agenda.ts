import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { RouterLink } from '@angular/router';
import { CurrencyPipe } from '@angular/common';
import { fechaPresentacion } from '../../shared/fecha-presentacion';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { BreakpointObserver } from '@angular/cdk/layout';
import {
  EMPTY,
  expand,
  finalize,
  map,
  Observable,
  reduce,
  Subscription,
  catchError,
  forkJoin,
  of,
} from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { ReservasApi } from '../../core/api/reservas-api';
import { SesionService } from '../../core/auth/sesion-service';
import { BarberoDto } from '../../core/modelos/catalogo';
import { BloqueoDto, JornadaDto } from '../../core/modelos/horarios';
import { EstadoTransicion, ReservaDto } from '../../core/modelos/reservas';
import { HorariosApi } from '../../core/api/horarios-api';
import { AvisosService } from '../../core/notificaciones/avisos-service';
import { fechaHoyLima, instanteLima } from '../../core/tiempo/instante-lima';
import { semanaLima, sumarDias } from '../../core/tiempo/semana-lima';
import { ESTADOS_RESERVA, ICONOS_ESTADO_RESERVA } from '../../shared/estado-reserva-chip';
import { TituloPagina } from '../../shared/titulo-pagina';
import { ReservaEsqueleto } from '../reservar/reserva-esqueleto';
import { AgendaAcciones } from './agenda-acciones';
import { NotaEquipo } from '../../shared/nota-equipo';
import { ClienteDto } from '../../core/modelos/clientes';
import { EstadoReservaChip } from '../../shared/estado-reserva-chip';
import { WhatsAppProfesional } from './whatsapp-profesional';
import { mostrarErrores } from '../../shared/formulario';
import { CancelarDialogo } from '../mis-citas/cancelar-dialogo';
import { AuditoriaDialogo } from './auditoria-dialogo';
import { ReprogramarDialogo } from './reprogramar-dialogo';
import { ACCIONES_TRANSICION, ResultadoAgenda, TransicionDialogo } from './transicion-dialogo';
import {
  bloqueosDelDia,
  carrilesCitas,
  jornadasDelDia,
  instanteMinutos,
  posicionCita,
} from './agenda-diseno';

interface GrupoAgenda {
  fecha: string;
  instante: string;
  filas: ReservaDto[];
}

const fechaValida: ValidatorFn = (control) => {
  const valor = String(control.value ?? '');
  const fecha = new Date(valor + 'T12:00:00Z');
  return /^\d{4}-\d{2}-\d{2}$/.test(valor) &&
    !Number.isNaN(fecha.getTime()) &&
    fecha.toISOString().slice(0, 10) === valor
    ? null
    : { fecha: true };
};
@Component({
  selector: 'app-agenda',
  imports: [
    CabeceraPagina,
    NotaEquipo,
    ReactiveFormsModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    AgendaAcciones,
    EstadoReservaChip,
    WhatsAppProfesional,
    ReservaEsqueleto,
    RouterLink,
    CurrencyPipe,
  ],
  templateUrl: './agenda.html',
  styleUrl: './agenda.scss',
  host: {
    '(keydown.escape)': 'cerrarDetalle()',
    '[class.con-detalle]': '!!detalle() && panelLateral()',
  },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Agenda {
  readonly negocio = inject(NegocioActual);
  private readonly api = inject(ReservasApi);
  private readonly barberosApi = inject(BarberosApi);
  private readonly horariosApi = inject(HorariosApi);
  private readonly dialogos = inject(MatDialog);
  private readonly snackbar = inject(MatSnackBar);
  private readonly avisos = inject(AvisosService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  readonly sesion = inject(SesionService);
  readonly escritorio = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 1200px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );
  /** Desde 1200 px el detalle es un panel lateral y la agenda le deja sitio; por debajo, hoja inferior. */
  readonly panelLateral = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 1200px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );
  readonly movil = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 767.98px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );
  private peticion?: Subscription;
  private peticionHorarios?: Subscription;
  readonly admin = computed(() => this.negocio.rol() === 'ADMIN');
  readonly formulario = new FormGroup({
    fecha: new FormControl(fechaHoyLima(), {
      nonNullable: true,
      validators: [Validators.required, fechaValida],
    }),
    vista: new FormControl<'dia' | 'semana'>('dia', { nonNullable: true }),
    barberoId: new FormControl<number | null>(null),
  });
  readonly vista = toSignal(this.formulario.controls.vista.valueChanges, {
    initialValue: this.formulario.controls.vista.value,
  });
  readonly barberos = signal<BarberoDto[]>([]);
  readonly filas = signal<ReservaDto[]>([]);
  readonly jornadasPorBarbero = signal<Record<number, JornadaDto[]>>({});
  readonly bloqueosPorBarbero = signal<Record<number, BloqueoDto[]>>({});
  readonly avisoHorarios = signal('');
  readonly detalle = signal<ReservaDto | null>(null);
  actualizarNota(ficha: ClienteDto) {
    const actualizar = (reserva: ReservaDto): ReservaDto =>
      reserva.cliente.fichaId === ficha.id
        ? {
            ...reserva,
            cliente: {
              ...reserva.cliente,
              notaEquipo: ficha.notaEquipo,
              notaActualizadaEn: ficha.notaActualizadaEn,
              puedeAnotar: ficha.puedeAnotar,
            },
          }
        : reserva;
    this.filas.update((filas) => filas.map(actualizar));
    this.detalle.update((reserva) => (reserva ? actualizar(reserva) : null));
  }
  private origenDetalle?: HTMLElement;
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly errorBarberos = signal('');
  readonly periodo = signal({ desde: fechaHoyLima(), hasta: fechaHoyLima() });
  readonly todos = signal(true);
  /** Barbero del filtro de la última carga (null = todos): manda en las columnas visibles. */
  readonly barberoCargado = signal<number | null>(null);
  readonly barberosVisibles = computed(() => {
    if (!this.admin()) {
      const id = this.negocio.usuario()?.barberoId;
      if (!id) return [];
      const reserva = this.filas().find((fila) => fila.barbero.id === id);
      return [{ id, nombre: reserva?.barbero.nombre ?? 'Mi agenda', activo: true }];
    }
    const barberoId = this.barberoCargado();
    if (barberoId !== null) {
      const elegido = this.barberos().find((barbero) => barbero.id === barberoId);
      return elegido ? [elegido] : [];
    }
    const ids = new Set(this.filas().map((fila) => fila.barbero.id));
    return this.barberos().filter((barbero) => barbero.activo || ids.has(barbero.id));
  });
  /** Carril de cada cita: por día y barbero en la vista diaria, por día en la semanal (citas de varios barberos). */
  readonly carrilesPorId = computed(() => {
    const semana = this.vista() === 'semana';
    const grupos = new Map<string, ReservaDto[]>();
    for (const reserva of this.filas()) {
      const clave =
        fechaHoyLima(0, new Date(reserva.inicio)) + (semana ? '' : '#' + reserva.barbero.id);
      grupos.set(clave, [...(grupos.get(clave) ?? []), reserva]);
    }
    const resultado = new Map<number, { lane: number; lanes: number }>();
    for (const filas of grupos.values())
      for (const [id, carril] of carrilesCitas(filas)) resultado.set(id, carril);
    return resultado;
  });
  readonly rangoHoras = computed(() => {
    let desde = 480;
    let hasta = 1200;
    for (const jornadas of Object.values(this.jornadasPorBarbero()))
      for (const jornada of jornadas) {
        desde = Math.min(desde, Math.floor(this.minutosHora(jornada.horaInicio) / 30) * 30);
        hasta = Math.max(hasta, Math.ceil(this.minutosHora(jornada.horaFin) / 30) * 30);
      }
    for (const reserva of this.filas()) {
      desde = Math.min(desde, Math.floor(instanteMinutos(reserva.inicio) / 30) * 30);
      hasta = Math.max(hasta, Math.ceil(instanteMinutos(reserva.fin) / 30) * 30);
    }
    return { desde: Math.max(0, desde), hasta: Math.min(1440, hasta) };
  });
  readonly siguiente = computed(() => {
    if (this.periodo().desde !== this.hoy) return null;
    const ahora = Date.now();
    return (
      this.filas()
        .filter((reserva) => reserva.estado !== 'CANCELADA')
        .sort((a, b) => Date.parse(a.inicio) - Date.parse(b.inicio))
        .find((reserva) => Date.parse(reserva.fin) > ahora) ?? null
    );
  });
  readonly horas = computed(() => {
    const { desde, hasta } = this.rangoHoras();
    const lista: number[] = [];
    for (let minuto = desde; minuto <= hasta; minuto += 30) lista.push(minuto);
    return lista;
  });
  /** Los siete días de la semana de la fecha elegida, para la tira del celular. */
  readonly tira = computed(() => {
    const { desde, hasta } = semanaLima(this.periodo().desde);
    // Solo se cargan las citas del día elegido: la tira no marca días con citas (sería engañoso).
    const dias: { fecha: string; nombre: string; etiqueta: string }[] = [];
    for (let fecha = desde; fecha <= hasta; fecha = sumarDias(fecha, 1))
      dias.push({ fecha, nombre: this.diaCorto(fecha), etiqueta: fechaPresentacion(fecha) });
    return dias;
  });
  readonly nombres = ESTADOS_RESERVA;
  readonly iconos = ICONOS_ESTADO_RESERVA;
  readonly acciones = Object.entries(ACCIONES_TRANSICION) as [EstadoTransicion, string][];
  readonly grupos = computed(() => {
    const { desde, hasta } = this.periodo();
    const grupos: GrupoAgenda[] = [];
    for (let fecha = desde; fecha <= hasta; fecha = sumarDias(fecha, 1)) {
      grupos.push({
        fecha,
        instante: instanteLima(fecha, '00:00'),
        filas: this.filas().filter((r) => fechaHoyLima(0, new Date(r.inicio)) === fecha),
      });
    }
    return grupos;
  });
  readonly bloques = computed(() => {
    const bloques: { dias: GrupoAgenda[]; filas: ReservaDto[] }[] = [];
    for (const grupo of this.grupos()) {
      const anterior = bloques.at(-1);
      if (this.vista() === 'semana' && !grupo.filas.length && anterior && !anterior.filas.length) {
        anterior.dias.push(grupo);
      } else bloques.push({ dias: [grupo], filas: grupo.filas });
    }
    return bloques;
  });
  readonly fecha = (instante: string) => fechaPresentacion(instante).toLowerCase();
  readonly hoy = fechaHoyLima();
  readonly conteos = computed(() =>
    Object.entries(ESTADOS_RESERVA)
      .map(([estado, nombre]) => ({
        estado,
        nombre,
        total: this.filas().filter((r) => r.estado === estado).length,
      }))
      .filter((grupo) => grupo.total > 0),
  );
  readonly resumen = computed(() => {
    const nombres: Record<string, [string, string]> = {
      EN_ATENCION: ['en atención', 'en atención'],
      PENDIENTE: ['pendiente', 'pendientes'],
      CONFIRMADA: ['confirmada', 'confirmadas'],
      COMPLETADA: ['completada', 'completadas'],
      CANCELADA: ['cancelada', 'canceladas'],
      NO_ASISTIO: ['no asistió', 'no asistieron'],
    };
    const detalles = Object.keys(nombres).flatMap((estado) => {
      const grupo = this.conteos().find((g) => g.estado === estado);
      return grupo ? [`${grupo.total} ${nombres[estado][grupo.total === 1 ? 0 : 1]}`] : [];
    });
    const total = this.filas().length;
    const detalle =
      detalles.length > 1
        ? detalles.slice(0, -1).join(', ') + ' y ' + detalles.at(-1)
        : detalles[0];
    return `${total} ${total === 1 ? 'cita' : 'citas'}${detalle ? ': ' + detalle : ''}.`;
  });
  diasVacios(dias: GrupoAgenda[]) {
    const nombres = dias.map(
      (dia) =>
        `${fechaPresentacion(dia.instante, 'dia').toLowerCase().replace(/\.$/, '')} ${fechaPresentacion(dia.instante, 'numero')}`,
    );
    return nombres.length > 2 ? `${nombres[0]} al ${nombres.at(-1)}` : nombres.join(' y ');
  }
  horaEtiqueta(minuto: number) {
    const horas = Math.floor(minuto / 60);
    const minutos = minuto % 60;
    return `${String(horas).padStart(2, '0')}:${String(minutos).padStart(2, '0')}`;
  }
  horaInstante(instante: string) {
    return this.horaEtiqueta(instanteMinutos(instante));
  }
  /** Teléfono peruano de nueve dígitos agrupado de tres en tres; otros formatos, tal cual. */
  telefono(numero: string) {
    return /^\d{9}$/.test(numero) ? numero.replace(/(\d{3})(\d{3})(\d{3})/, '$1 $2 $3') : numero;
  }
  /** Día de la semana abreviado (lun, mar…) para las cabeceras compactas. */
  diaCorto(fecha: string) {
    return fechaPresentacion(fecha, 'dia').replace(/\.$/, '');
  }
  diaNumero(fecha: string) {
    return fecha.slice(8, 10);
  }
  minutosHora(hora: string) {
    const [horas, minutos] = hora.split(':').map(Number);
    return horas * 60 + (minutos || 0);
  }
  /** Medianoche de Lima del día visible, para nombres accesibles. */
  instanteDia() {
    return instanteLima(this.periodo().desde, '00:00');
  }
  /** Minuto actual en Lima, para la línea «Ahora» de la cuadrícula. */
  minutoAhora() {
    return instanteMinutos(new Date(Date.now()).toISOString());
  }
  /** Nombre accesible de un bloque: horario, cliente, servicio (con barbero si se ven todos) y estado. */
  etiquetaCita(reserva: ReservaDto) {
    const barbero = this.todos() ? ' con ' + reserva.barbero.nombre : '';
    return (
      `${this.horaInstante(reserva.inicio)} a ${this.horaInstante(reserva.fin)}, ` +
      `${reserva.cliente.nombre}, ${reserva.servicio.nombre}${barbero}, ${ESTADOS_RESERVA[reserva.estado]}`
    );
  }
  horaActualLima() {
    const partes = new Intl.DateTimeFormat('en-GB', {
      timeZone: 'America/Lima',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    }).formatToParts(new Date(Date.now()));
    const hora = partes.find((parte) => parte.type === 'hour')?.value ?? '00';
    const minuto = partes.find((parte) => parte.type === 'minute')?.value ?? '00';
    return `${hora}:${minuto}`;
  }
  citasBarbero(barberoId: number) {
    return this.filas().filter((reserva) => reserva.barbero.id === barberoId);
  }
  posicion(reserva: ReservaDto) {
    return posicionCita(reserva.inicio, reserva.fin, this.rangoHoras().desde);
  }
  jornadas(barberoId: number, fecha: string) {
    return jornadasDelDia(this.jornadasPorBarbero()[barberoId] ?? [], fecha);
  }
  /** Bloqueos del día acotados a las horas visibles, para que el motivo quede a la vista. */
  bloqueos(barberoId: number, fecha: string) {
    const { desde, hasta } = this.rangoHoras();
    return bloqueosDelDia(this.bloqueosPorBarbero()[barberoId] ?? [], fecha)
      .map((b) => ({ ...b, desde: Math.max(b.desde, desde), hasta: Math.min(b.hasta, hasta) }))
      .filter((b) => b.hasta > b.desde);
  }
  iniciales(nombre: string) {
    return nombre
      .split(/\s+/)
      .filter(Boolean)
      .slice(0, 2)
      .map((parte) => parte[0])
      .join('')
      .toUpperCase();
  }
  readonly posicionAhora = computed(() => {
    const periodo = this.periodo();
    if (periodo.desde !== this.hoy || periodo.hasta !== this.hoy) return -1;
    const posicion = this.filas().findIndex((r) => Date.parse(r.inicio) > Date.now());
    return posicion === -1 ? this.filas().length : posicion;
  });
  primeraTransicion(reserva: ReservaDto) {
    return this.acciones.find(([estado]) => reserva.permisos.transiciones.includes(estado))?.[0];
  }
  moverFecha(direccion: number) {
    const { fecha, vista } = this.formulario.getRawValue();
    this.formulario.controls.fecha.setValue(
      sumarDias(fecha, direccion * (vista === 'semana' ? 7 : 1)),
    );
    this.cargar();
  }
  irHoy() {
    this.formulario.controls.fecha.setValue(this.hoy);
    this.cargar();
  }
  constructor() {
    const titulo = inject(TituloPagina);
    titulo.texto.set('Agenda');
    titulo.actualizarAgenda.set({
      ejecutar: () => this.cargar(),
      desactivada: () => this.formulario.invalid,
    });
    this.destroyRef.onDestroy(() => {
      titulo.texto.set(null);
      titulo.actualizarAgenda.set(null);
    });
    if (this.admin()) this.cargarBarberos();
    this.cargar();
  }
  cargarBarberos() {
    this.errorBarberos.set('');
    this.barberosApi
      .listar(true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (datos) => {
          this.barberos.set(datos);
          // Si las citas llegaron antes que el catálogo, las columnas y sus horarios aún no se pidieron.
          if (!this.cargando() && !this.mensaje()) this.cargarHorarios();
        },
        error: (error) => this.errorBarberos.set(mostrarErrores(new FormGroup({}), error)),
      });
  }
  cargar() {
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    this.peticion?.unsubscribe();
    this.peticionHorarios?.unsubscribe();
    const { fecha, vista, barberoId } = this.formulario.getRawValue();
    const periodo = vista === 'semana' ? semanaLima(fecha) : { desde: fecha, hasta: fecha };
    this.periodo.set(periodo);
    this.todos.set(this.admin() && barberoId === null);
    this.barberoCargado.set(this.admin() ? barberoId : null);
    this.filas.set([]);
    this.detalle.set(null);
    this.jornadasPorBarbero.set({});
    this.bloqueosPorBarbero.set({});
    this.avisoHorarios.set('');
    this.mensaje.set('');
    this.cargando.set(true);
    const consulta = {
      ...periodo,
      tamano: 100,
      ...(this.admin() && barberoId !== null ? { barberoId } : {}),
    };
    this.peticion = this.api
      .agenda({ ...consulta, pagina: 0 })
      .pipe(
        // Lee todas las páginas del periodo; no omite citas cuando hay más de cien.
        expand((pagina) =>
          pagina.pagina + 1 < pagina.totalPaginas
            ? this.api.agenda({ ...consulta, pagina: pagina.pagina + 1 })
            : EMPTY,
        ),
        reduce((filas, pagina) => [...filas, ...pagina.contenido], [] as ReservaDto[]),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (filas) => {
          const ordenadas = filas.sort(
            (a, b) => Date.parse(a.inicio) - Date.parse(b.inicio) || a.id - b.id,
          );
          this.filas.set(ordenadas);
          this.cargarHorarios();
        },
        error: (error) => this.mensaje.set(mostrarErrores(this.formulario, error)),
      });
  }
  private cargarHorarios() {
    const ids = this.admin()
      ? this.barberosVisibles().map((barbero) => barbero.id)
      : [this.negocio.usuario()?.barberoId].filter((id): id is number => !!id);
    if (!ids.length) return;
    const periodo = this.periodo();
    let fallos = 0;
    const peticiones = ids.map((id) =>
      forkJoin({
        jornadas: this.horariosApi
          .jornadas(id)
          .pipe(catchError(() => (fallos++, of(null as JornadaDto[] | null)))),
        bloqueos: this.horariosApi
          .bloqueos(id, periodo.desde, periodo.hasta)
          .pipe(catchError(() => (fallos++, of(null as BloqueoDto[] | null)))),
      }),
    );
    this.peticionHorarios?.unsubscribe();
    this.peticionHorarios = forkJoin(peticiones)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((resultados) => {
        const jornadas: Record<number, JornadaDto[]> = {};
        const bloqueos: Record<number, BloqueoDto[]> = {};
        ids.forEach((id, indice) => {
          const resultado = resultados[indice];
          if (!resultado) return;
          if (resultado.jornadas) jornadas[id] = resultado.jornadas;
          if (resultado.bloqueos) bloqueos[id] = resultado.bloqueos;
        });
        this.jornadasPorBarbero.set(jornadas);
        this.bloqueosPorBarbero.set(bloqueos);
        this.avisoHorarios.set(
          fallos ? 'Los horarios no están disponibles; se muestran las citas sin sombreado.' : '',
        );
      });
  }
  seleccionar(reserva: ReservaDto, evento: Event) {
    const origen = evento.currentTarget;
    if (!(origen instanceof HTMLElement)) {
      throw new TypeError('El origen del detalle debe ser un elemento HTML.');
    }
    this.origenDetalle = origen;
    this.detalle.set(reserva);
    // El foco entra en el panel (su botón «Cerrar») en cuanto se dibuja.
    setTimeout(() =>
      this.host.nativeElement.querySelector<HTMLElement>('[data-cerrar-detalle]')?.focus(),
    );
  }
  /** Cierra el detalle y devuelve el foco al bloque que lo abrió; sin detalle abierto no hace nada. */
  cerrarDetalle() {
    if (!this.detalle()) return;
    this.detalle.set(null);
    const origen = this.origenDetalle;
    this.origenDetalle = undefined;
    queueMicrotask(() => origen?.focus());
  }
  transicionar(reserva: ReservaDto, estado: EstadoTransicion) {
    if (!reserva.permisos.transiciones.includes(estado)) return;
    this.trasCambio(
      this.dialogos
        .open(TransicionDialogo, {
          data: { reserva, estado },
          width: '480px',
          maxWidth: 'calc(100vw - 32px)',
        })
        .afterClosed(),
    );
  }
  cancelar(reserva: ReservaDto) {
    if (!this.admin() || !reserva.permisos.cancelar) return;
    this.trasCambio(
      this.dialogos
        .open(CancelarDialogo, {
          data: { ...reserva, motivoObligatorio: true },
          width: '480px',
          maxWidth: 'calc(100vw - 32px)',
        })
        .afterClosed(),
    );
  }
  reprogramar(reserva: ReservaDto) {
    if (!this.admin() || !reserva.permisos.reprogramar) return;
    this.trasCambio(
      this.dialogos
        .open(ReprogramarDialogo, {
          data: { reserva, barberos: this.barberos() },
          width: '540px',
          maxWidth: 'calc(100vw - 32px)',
        })
        .afterClosed(),
    );
  }
  verCambios(reserva: ReservaDto) {
    this.dialogos.open(AuditoriaDialogo, {
      data: reserva,
      width: '760px',
      maxWidth: 'calc(100vw - 32px)',
    });
  }
  private trasCambio(resultado: Observable<ResultadoAgenda | 'cancelada' | undefined>) {
    resultado.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((valor) => {
      if (!valor) return;
      this.snackbar.open(
        valor === 'actualizada'
          ? 'La agenda cambió. Recargamos los datos; revise la cita antes de intentar nuevamente.'
          : 'La cita fue actualizada.',
        'Cerrar',
        { duration: 6000 },
      );
      this.cargar();
      this.avisos.actualizar();
    });
  }
}
