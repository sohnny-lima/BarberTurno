import { BreakpointObserver } from '@angular/cdk/layout';
import { CurrencyPipe } from '@angular/common';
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
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorIntl, MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, ParamMap, Router, UrlTree } from '@angular/router';
import {
  catchError,
  distinctUntilChanged,
  finalize,
  map,
  Observable,
  of,
  Subject,
  switchMap,
  takeUntil,
  timer,
} from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { ReservasApi } from '../../core/api/reservas-api';
import { BarberoDto } from '../../core/modelos/catalogo';
import { EstadoReserva, EstadoTransicion, ReservaDto } from '../../core/modelos/reservas';
import { fechaCivil, fechaDatepicker } from '../../core/tiempo/fecha-datepicker';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { EstadoContenido } from '../../shared/estado-contenido';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { ListaAdaptable } from '../../shared/lista-adaptable';
import { ESTADOS_RESERVA, EstadoReservaChip } from '../../shared/estado-reserva-chip';
import { fechaPresentacion } from '../../shared/fecha-presentacion';
import { mostrarErrores } from '../../shared/formulario';
import { paginadorEspanol } from '../../shared/paginador-es';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { CancelarDialogo, ResultadoCancelacion } from '../mis-citas/cancelar-dialogo';
import { AuditoriaDialogo } from '../agenda/auditoria-dialogo';
import { ReprogramarDialogo } from '../agenda/reprogramar-dialogo';
import { ResultadoAgenda, TransicionDialogo } from '../agenda/transicion-dialogo';
import { CitaDetalle } from './cita-detalle';

type PresetFechas = 'treinta' | 'hoy' | 'siete' | 'mes' | 'propio';
interface FiltrosCitas {
  desde: string;
  hasta: string;
  barberoId?: number;
  estado?: EstadoReserva;
  q?: string;
  pagina: number;
  tamano: number;
}

/**
 * Lista paginada de citas para administración; comparte filtros de servidor, acciones y diálogos con Agenda.
 */
@Component({
  selector: 'app-citas',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDatepickerModule,
    MatFormFieldModule,
    MatInputModule,
    MatPaginatorModule,
    MatSelectModule,
    CabeceraPagina,
    EstadoContenido,
    ListaAdaptable,
    EstadoReservaChip,
    FechaLimaPipe,
    CitaDetalle,
    CurrencyPipe,
  ],
  providers: [
    provideNativeDateAdapter(),
    { provide: MatPaginatorIntl, useFactory: paginadorEspanol },
  ],
  templateUrl: './citas.html',
  styleUrl: './citas.scss',
  host: {
    '(keydown.escape)': 'cerrarDetalle()',
    '[class.con-detalle]': '!!detalle() && panelLateral()',
  },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Citas {
  readonly negocio = inject(NegocioActual);
  private readonly api = inject(ReservasApi);
  private readonly barberosApi = inject(BarberosApi);
  private readonly dialogos = inject(MatDialog);
  private readonly snackbar = inject(MatSnackBar);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly solicitudes = new Subject<FiltrosCitas>();
  private readonly escrituraUrl = { pendiente: false };
  private readonly cancelarBusquedaPendiente = new Subject<void>();
  private restaurando = false;
  private origenDetalle?: HTMLElement;
  private idDetalle?: number;
  private ultimoTextoAplicado = '';

  readonly escritorio = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 1024px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );
  /** Desde 1200 px el detalle es un panel lateral con hueco; por debajo, hoja inferior (como la Agenda). */
  readonly panelLateral = toSignal(
    inject(BreakpointObserver)
      .observe('(min-width: 1200px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );
  readonly admin = computed(() => this.negocio.rol() === 'ADMIN');
  readonly formulario = new FormGroup({
    q: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(60)] }),
    fechasPreset: new FormControl<PresetFechas>('treinta', { nonNullable: true }),
    fechas: new FormGroup({
      desde: new FormControl<Date | null>(fechaDatepicker(fechaHoyLima()), Validators.required),
      hasta: new FormControl<Date | null>(fechaDatepicker(fechaHoyLima(30)), Validators.required),
    }),
    barberoId: new FormControl<number | null>(null),
    estado: new FormControl<EstadoReserva | null>(null),
  });
  readonly estados = Object.entries(ESTADOS_RESERVA).map(([estado, nombre]) => ({
    estado: estado as EstadoReserva,
    nombre,
  }));
  readonly barberos = signal<BarberoDto[]>([]);
  readonly filas = signal<ReservaDto[]>([]);
  readonly detalle = signal<ReservaDto | null>(null);
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly errorBarberos = signal('');
  readonly filtrosMovilAbiertos = signal(false);
  readonly pagina = signal(0);
  readonly tamano = signal(20);
  readonly total = signal(0);
  readonly textoBusqueda = signal('');
  readonly terminoCorto = computed(() => this.textoBusqueda().trim().length === 1);
  readonly busquedaActiva = computed(() => this.textoBusqueda().trim().length >= 2);

  constructor() {
    this.solicitudes
      .pipe(
        switchMap((filtros) => {
          this.cargando.set(true);
          this.mensaje.set('');
          return this.api.agenda(filtros).pipe(
            catchError((error) => {
              this.filas.set([]);
              this.total.set(0);
              this.detalle.set(null);
              this.mensaje.set(mostrarErrores(this.formulario, error));
              return of(null);
            }),
            finalize(() => this.cargando.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((pagina) => {
        if (!pagina) return;
        this.filas.set(pagina.contenido);
        this.total.set(pagina.totalElementos);
        this.tamano.set(pagina.tamano);
        this.pagina.set(pagina.pagina);
        this.detalle.set(
          this.idDetalle === undefined
            ? null
            : (pagina.contenido.find((reserva) => reserva.id === this.idDetalle) ?? null),
        );
        if (!this.detalle()) this.idDetalle = undefined;
      });

    this.formulario.controls.q.valueChanges
      .pipe(
        switchMap((texto) =>
          timer(300).pipe(
            takeUntil(this.cancelarBusquedaPendiente),
            map(() => texto),
          ),
        ),
        distinctUntilChanged(),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((valor) => {
        const texto = valor.trim();
        if (this.restaurando) return;
        if (texto === this.ultimoTextoAplicado) return;
        this.ultimoTextoAplicado = texto;
        this.cambiarFiltros();
      });
    this.formulario.controls.q.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((texto) => this.textoBusqueda.set(texto));
    this.formulario.controls.fechasPreset.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((preset) => {
        if (!this.restaurando) this.cambiarPreset(preset);
      });
    this.formulario.controls.fechas.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (this.restaurando) return;
        if (this.formulario.controls.fechasPreset.value !== 'propio') {
          this.formulario.controls.fechasPreset.setValue('propio', { emitEvent: false });
        }
        this.cambiarFiltros();
      });
    this.formulario.controls.barberoId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.restaurando) this.cambiarFiltros();
      });
    this.formulario.controls.estado.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        if (!this.restaurando) this.cambiarFiltros();
      });

    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((parametros) => {
      if (this.escrituraUrl.pendiente) {
        this.escrituraUrl.pendiente = false;
        return;
      }
      this.restaurar(parametros);
      this.cargar();
    });
    if (this.admin()) this.cargarBarberos();
  }

  buscar() {
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    this.cambiarFiltros();
  }

  paginar(evento: PageEvent) {
    this.pagina.set(evento.pageIndex);
    this.tamano.set(evento.pageSize);
    this.sincronizarUrl();
  }

  cambiarPreset(preset: PresetFechas) {
    if (preset === 'propio') return;
    const hoy = fechaHoyLima();
    const desde = fechaDatepicker(hoy);
    let hasta = fechaDatepicker(fechaHoyLima(30));
    if (preset === 'hoy') hasta = desde;
    if (preset === 'siete') hasta = fechaDatepicker(fechaHoyLima(6));
    if (preset === 'mes') {
      const [ano, mes] = hoy.split('-').map(Number);
      hasta = new Date(ano, mes, 0);
    }
    this.formulario.controls.fechas.setValue({ desde, hasta }, { emitEvent: false });
    this.cambiarFiltros();
  }

  cargarBarberos() {
    this.errorBarberos.set('');
    this.barberosApi
      .listar(true)
      .pipe(
        catchError((error) => {
          this.errorBarberos.set(mostrarErrores(this.formulario, error));
          return of(null);
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((barberos) => {
        if (barberos) this.barberos.set(barberos);
      });
  }

  cargar() {
    const filtros = this.obtenerFiltros();
    if (!filtros) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.solicitudes.next(filtros);
  }

  reintentar() {
    this.cargar();
  }

  seleccionar(reserva: ReservaDto, evento: Event) {
    const origen = evento.currentTarget;
    if (!(origen instanceof HTMLElement)) {
      throw new TypeError('El origen del detalle debe ser un elemento HTML.');
    }
    this.origenDetalle = origen;
    this.idDetalle = reserva.id;
    this.detalle.set(reserva);
    setTimeout(() =>
      this.host.nativeElement.querySelector<HTMLElement>('[data-cerrar-detalle]')?.focus(),
    );
  }

  cerrarDetalle() {
    if (!this.detalle()) return;
    this.detalle.set(null);
    this.idDetalle = undefined;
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
          maxWidth: 'calc(100vw - var(--espacio-8))',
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
          maxWidth: 'calc(100vw - var(--espacio-8))',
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
          maxWidth: 'calc(100vw - var(--espacio-8))',
        })
        .afterClosed(),
    );
  }

  verCambios(reserva: ReservaDto) {
    this.dialogos.open(AuditoriaDialogo, {
      data: reserva,
      width: '760px',
      maxWidth: 'calc(100vw - var(--espacio-8))',
    });
  }

  fecha(valor: string) {
    return fechaPresentacion(valor);
  }

  private trasCambio(resultado: Observable<ResultadoAgenda | ResultadoCancelacion | undefined>) {
    resultado.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((valor) => {
      if (!valor) return;
      this.snackbar.open(
        valor === 'actualizada'
          ? 'La cita cambió. Recargamos la lista; revise los datos antes de continuar.'
          : 'La cita fue actualizada.',
        'Cerrar',
        { duration: 6000 },
      );
      this.cargar();
    });
  }

  private cambiarFiltros() {
    this.pagina.set(0);
    this.idDetalle = undefined;
    this.detalle.set(null);
    this.ultimoTextoAplicado = this.formulario.controls.q.value.trim();
    this.sincronizarUrl();
  }

  private sincronizarUrl() {
    const filtros = this.obtenerFiltros();
    if (!filtros) return;
    const queryParams = {
      q: filtros.q ?? null,
      desde: filtros.desde,
      hasta: filtros.hasta,
      barberoId: filtros.barberoId ?? null,
      estado: filtros.estado ?? null,
      pagina: filtros.pagina,
      tamano: filtros.tamano,
    };
    const destino: UrlTree = this.router.createUrlTree([], {
      relativeTo: this.route,
      queryParams,
    });
    if (this.router.serializeUrl(destino) === this.router.url) {
      this.cargar();
      return;
    }
    this.escrituraUrl.pendiente = true;
    this.cargar();
    void this.router
      .navigate([], {
        relativeTo: this.route,
        queryParams,
        replaceUrl: true,
      })
      .then(() => {
        this.escrituraUrl.pendiente = false;
      });
  }

  private obtenerFiltros(): FiltrosCitas | null {
    const fechas = this.formulario.controls.fechas.getRawValue();
    if (!fechas.desde || !fechas.hasta || this.formulario.invalid) return null;
    const texto = this.formulario.controls.q.value.trim();
    return {
      desde: fechaCivil(fechas.desde),
      hasta: fechaCivil(fechas.hasta),
      pagina: this.pagina(),
      tamano: this.tamano(),
      ...(this.admin() && this.formulario.controls.barberoId.value !== null
        ? { barberoId: this.formulario.controls.barberoId.value }
        : {}),
      ...(this.formulario.controls.estado.value
        ? { estado: this.formulario.controls.estado.value }
        : {}),
      ...(texto.length >= 2 ? { q: texto } : {}),
    };
  }

  private restaurar(parametros: ParamMap) {
    this.cancelarBusquedaPendiente.next();
    const tieneRango = parametros.has('desde') || parametros.has('hasta');
    const desde = this.fechaParametro(parametros.get('desde')) ?? fechaHoyLima();
    const hasta = this.fechaParametro(parametros.get('hasta')) ?? fechaHoyLima(30);
    const q = parametros.get('q') ?? '';
    const estado = parametros.get('estado') as EstadoReserva | null;
    const barbero = Number(parametros.get('barberoId'));
    const pagina = Number(parametros.get('pagina'));
    const tamano = Number(parametros.get('tamano'));
    this.restaurando = true;
    try {
      this.formulario.patchValue(
        {
          q: q.length >= 2 && q.length <= 60 ? q : '',
          fechasPreset: tieneRango ? 'propio' : 'treinta',
          fechas: { desde: fechaDatepicker(desde), hasta: fechaDatepicker(hasta) },
          barberoId: Number.isInteger(barbero) && barbero > 0 ? barbero : null,
          estado: estado && estado in ESTADOS_RESERVA ? estado : null,
        },
        { emitEvent: false },
      );
      this.textoBusqueda.set(q.length >= 2 && q.length <= 60 ? q : '');
      this.ultimoTextoAplicado = this.formulario.controls.q.value.trim();
      this.pagina.set(Number.isInteger(pagina) && pagina >= 0 ? pagina : 0);
      this.tamano.set([20, 50, 100].includes(tamano) ? tamano : 20);
    } finally {
      this.restaurando = false;
    }
  }

  private fechaParametro(valor: string | null): string | null {
    if (!valor || !/^\d{4}-\d{2}-\d{2}$/.test(valor)) return null;
    const fecha = new Date(valor + 'T12:00:00Z');
    return Number.isNaN(fecha.getTime()) || fecha.toISOString().slice(0, 10) !== valor
      ? null
      : valor;
  }
}
