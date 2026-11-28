import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { catchError, EMPTY, expand, finalize, of, reduce, Subscription } from 'rxjs';
import { ReservasApi } from '../../core/api/reservas-api';
import { ServiciosApi } from '../../core/api/servicios-api';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { ReservaDto } from '../../core/modelos/reservas';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { EstadoContenido } from '../../shared/estado-contenido';
import { EstadoReservaChip } from '../../shared/estado-reserva-chip';
import { TituloPagina } from '../../shared/titulo-pagina';

/**
 * Pantalla principal del dueño o encargado con el resumen operativo del día.
 *
 * Muestra el balance diario de citas por estado, accesos directos, avisos de citas
 * que esperan confirmación y la lista de las próximas reservas activas.
 */
@Component({
  selector: 'app-inicio',
  imports: [RouterLink, MatButtonModule, FechaLimaPipe, EstadoReservaChip, EstadoContenido],
  templateUrl: './inicio.html',
  styleUrl: './inicio.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Inicio {
  readonly negocio = inject(NegocioActual);
  private readonly reservasApi = inject(ReservasApi);
  private readonly serviciosApi = inject(ServiciosApi);
  private readonly destroyRef = inject(DestroyRef);
  private peticion?: Subscription;

  /** Indicador de carga de la agenda diaria. */
  readonly cargando = signal(true);

  /** Mensaje de error ante fallos en la consulta de la agenda. */
  readonly error = signal('');

  /** Lista completa de reservas del día obtenidas desde el servidor. */
  readonly filas = signal<ReservaDto[]>([]);

  /** Indica si la barbería no posee ningún servicio activo configurado. */
  readonly sinServiciosActivos = signal(false);

  /** Total de citas programadas para el día de hoy. */
  readonly totalHoy = computed(() => this.filas().length);

  /** Cantidad de citas en estado PENDIENTE que esperan confirmación. */
  readonly porConfirmar = computed(
    () => this.filas().filter((r) => r.estado === 'PENDIENTE').length,
  );

  /** Cantidad de citas actualmente en proceso de atención. */
  readonly enAtencion = computed(
    () => this.filas().filter((r) => r.estado === 'EN_ATENCION').length,
  );

  /** Cantidad de citas marcadas como completadas en el día. */
  readonly completadas = computed(
    () => this.filas().filter((r) => r.estado === 'COMPLETADA').length,
  );

  /** Frase titular de bienvenida con el resumen de actividad. */
  readonly fraseTitulo = computed(() => {
    const total = this.totalHoy();
    const pendientes = this.porConfirmar();
    const palabra = total === 1 ? 'cita' : 'citas';
    return `${total} ${palabra} hoy, ${pendientes} por confirmar`;
  });

  /** Cuatro indicadores numéricos principales del día. */
  readonly kpis = computed(() => [
    { titulo: 'Citas hoy', valor: this.totalHoy() },
    { titulo: 'Por confirmar', valor: this.porConfirmar() },
    { titulo: 'En atención', valor: this.enAtencion() },
    { titulo: 'Completadas', valor: this.completadas() },
  ]);

  /** Próximas cinco citas no terminadas para mostrar en la lista principal. */
  readonly loQueSigue = computed(() =>
    this.filas()
      .filter(
        (r) => r.estado !== 'COMPLETADA' && r.estado !== 'CANCELADA' && r.estado !== 'NO_ASISTIO',
      )
      .slice(0, 5),
  );

  /**
   * Configura el título de la página y desencadena las consultas iniciales.
   */
  constructor() {
    const titulo = inject(TituloPagina);
    titulo.texto.set('Inicio');
    this.destroyRef.onDestroy(() => {
      titulo.texto.set(null);
    });

    this.cargar();
    this.consultarServicios();
  }

  /**
   * Consulta la agenda completa del día en curso para la sede actual.
   */
  cargar(): void {
    this.peticion?.unsubscribe();
    this.cargando.set(true);
    this.error.set('');

    const hoy = fechaHoyLima();
    const consulta = { desde: hoy, hasta: hoy, tamano: 100 };

    this.peticion = this.reservasApi
      .agenda({ ...consulta, pagina: 0 })
      .pipe(
        expand((pagina) =>
          pagina.pagina + 1 < pagina.totalPaginas
            ? this.reservasApi.agenda({ ...consulta, pagina: pagina.pagina + 1 })
            : EMPTY,
        ),
        reduce((acumulado, pagina) => [...acumulado, ...pagina.contenido], [] as ReservaDto[]),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (filas) => {
          this.filas.set(
            filas.sort((a, b) => Date.parse(a.inicio) - Date.parse(b.inicio) || a.id - b.id),
          );
        },
        error: (err: unknown) => {
          const mensaje =
            err &&
            typeof err === 'object' &&
            'error' in err &&
            typeof (err as { error?: { mensaje?: string } }).error?.mensaje === 'string'
              ? (err as { error: { mensaje: string } }).error.mensaje
              : 'No se pudo cargar la agenda del día.';
          this.error.set(mensaje);
        },
      });
  }

  /**
   * Consulta el catálogo de servicios para detectar barberías recién creadas sin servicios activos.
   */
  private consultarServicios(): void {
    this.serviciosApi
      .listar()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError(() => of(null)),
      )
      .subscribe((servicios) => {
        if (servicios !== null) {
          const tieneActivos = servicios.some((servicio) => servicio.activo);
          this.sinServiciosActivos.set(!tieneActivos);
        }
      });
  }
}
