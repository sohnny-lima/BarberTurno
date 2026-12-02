import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatPaginatorIntl, MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, of, Subscription } from 'rxjs';
import { ClientesApi } from '../../core/api/clientes-api';
import { ReservasApi } from '../../core/api/reservas-api';
import { ClienteDto, ClienteResumenDto } from '../../core/modelos/clientes';
import { ReservaDto } from '../../core/modelos/reservas';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { marcarPresentado } from '../../core/notificaciones/errores-presentados';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { fechaHoyLima } from '../../core/tiempo/instante-lima';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { EstadoReservaChip } from '../../shared/estado-reserva-chip';
import { mostrarErrores } from '../../shared/formulario';
import { ListaAdaptable } from '../../shared/lista-adaptable';
import { paginadorEspanol } from '../../shared/paginador-es';
import { ClienteEditarDialogo } from './cliente-editar-dialogo';
import { NotaEquipo } from '../../shared/nota-equipo';

@Component({
  selector: 'app-cliente-ficha',
  imports: [
    NotaEquipo,
    RouterLink,
    FechaLimaPipe,
    CabeceraPagina,
    EstadoContenido,
    EstadoReservaChip,
    ListaAdaptable,
    MatButtonModule,
    MatPaginatorModule,
  ],
  providers: [{ provide: MatPaginatorIntl, useFactory: paginadorEspanol }],
  templateUrl: './cliente-ficha.html',
  styleUrl: './cliente-ficha.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ClienteFicha {
  readonly negocio = inject(NegocioActual);
  readonly soloLectura = this.negocio.soloLectura;
  private readonly clientesApi = inject(ClientesApi);
  private readonly reservasApi = inject(ReservasApi);
  private readonly dialogos = inject(MatDialog);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private peticionFicha?: Subscription;
  private peticionHistorial?: Subscription;

  readonly id = input<string | number>();
  readonly fichaId = signal<number | null>(null);
  readonly cliente = signal<ClienteDto | null>(null);
  readonly resumenInicial = signal<ClienteResumenDto | null>(null);
  readonly cargandoFicha = signal(true);
  readonly noEncontrado = signal(false);
  readonly mensajeFicha = signal('');
  readonly editando = signal(false);

  readonly desde = fechaHoyLima(-365);
  readonly hasta = fechaHoyLima(0);
  /** Periodo del historial en dd/MM/aaaa para el usuario; la API sigue recibiendo yyyy-MM-dd (V2-CIERRE). */
  readonly periodo = `${this.fechaVisible(this.desde)} a ${this.fechaVisible(this.hasta)}`;
  readonly filas = signal<ReservaDto[]>([]);
  readonly cargandoHistorial = signal(false);
  readonly historialCargado = signal(false);
  readonly mensajeHistorial = signal('');
  readonly pagina = signal(0);
  readonly tamano = signal(20);
  readonly total = signal(0);

  readonly estadisticas = computed(() => {
    const base = this.resumenInicial();
    const lista = this.filas();
    const completadasLista = lista.filter((r) => r.estado === 'COMPLETADA').length;
    const inasistenciasLista = lista.filter((r) => r.estado === 'NO_ASISTIO').length;
    const canceladasLista = lista.filter((r) => r.estado === 'CANCELADA').length;
    if (!this.historialCargado() && base) {
      return {
        citas: base.citas,
        completadas: base.completadas,
        inasistencias: base.inasistencias,
        canceladas: base.canceladas,
      };
    }
    return {
      citas: Math.max(base?.citas ?? 0, this.total()),
      completadas: Math.max(base?.completadas ?? 0, completadasLista),
      inasistencias: Math.max(base?.inasistencias ?? 0, inasistenciasLista),
      canceladas: Math.max(base?.canceladas ?? 0, canceladasLista),
    };
  });

  constructor() {
    const estadoNav = (typeof history !== 'undefined' ? history.state : null) as {
      resumen?: ClienteResumenDto;
    } | null;
    if (estadoNav?.resumen) {
      this.resumenInicial.set(estadoNav.resumen);
    }

    const flujoParams =
      this.route.paramMap ?? of(this.route.snapshot?.paramMap ?? { get: () => null });
    flujoParams.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const texto = params.get('id');
      if (texto !== null) this.establecerId(texto);
    });

    effect(() => {
      const valorInput = this.id();
      if (valorInput !== undefined) {
        this.establecerId(String(valorInput));
      }
    });
  }

  private establecerId(texto: string) {
    const num = Number(texto);
    if (!Number.isSafeInteger(num) || num <= 0) {
      this.fichaId.set(null);
      this.cliente.set(null);
      this.noEncontrado.set(true);
      this.cargandoFicha.set(false);
      return;
    }
    if (this.fichaId() === num && (this.cliente() || this.noEncontrado())) return;
    this.fichaId.set(num);
    if (this.resumenInicial()?.id !== num) {
      this.resumenInicial.set(null);
    }
    this.pagina.set(0);
    this.cargarTodo();
  }

  cargarTodo() {
    const id = this.fichaId();
    if (id === null) return;
    this.peticionFicha?.unsubscribe();
    this.peticionHistorial?.unsubscribe();
    this.cargandoFicha.set(true);
    this.noEncontrado.set(false);
    this.mensajeFicha.set('');
    this.peticionFicha = this.clientesApi
      .obtener(id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargandoFicha.set(false)),
      )
      .subscribe({
        next: (datos) => {
          this.cliente.set(datos);
          this.cargarHistorial();
        },
        error: (error: HttpErrorResponse) => {
          this.cliente.set(null);
          if (error.status === 404) {
            marcarPresentado(error);
            this.noEncontrado.set(true);
            return;
          }
          this.mensajeFicha.set(mostrarErrores(new FormGroup({}), error));
        },
      });
  }

  cargarHistorial() {
    const id = this.fichaId();
    if (id === null) return;
    this.peticionHistorial?.unsubscribe();
    this.cargandoHistorial.set(true);
    this.mensajeHistorial.set('');
    this.peticionHistorial = this.reservasApi
      .agenda({
        desde: this.desde,
        hasta: this.hasta,
        fichaId: id,
        pagina: this.pagina(),
        tamano: this.tamano(),
      })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargandoHistorial.set(false)),
      )
      .subscribe({
        next: (p) => {
          this.filas.set(p.contenido);
          this.total.set(p.totalElementos);
          this.historialCargado.set(true);
        },
        error: (error: HttpErrorResponse) => {
          this.filas.set([]);
          this.total.set(0);
          this.mensajeHistorial.set(mostrarErrores(new FormGroup({}), error));
        },
      });
  }

  paginar(evento: PageEvent) {
    this.pagina.set(evento.pageIndex);
    this.tamano.set(evento.pageSize);
    this.cargarHistorial();
  }

  editar() {
    const actual = this.cliente();
    if (!actual || this.editando() || this.soloLectura()) return;
    this.editando.set(true);
    this.dialogos
      .open(ClienteEditarDialogo, {
        data: actual,
        width: '480px',
        maxWidth: 'calc(100vw - 32px)',
      })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((actualizado: ClienteDto | undefined) => {
        this.editando.set(false);
        if (actualizado) {
          this.cliente.set(actualizado);
        }
      });
  }

  formatearTelefono(numero: string) {
    return /^\d{9}$/.test(numero) ? numero.replace(/(\d{3})(\d{3})(\d{3})/, '$1 $2 $3') : numero;
  }

  private fechaVisible(iso: string) {
    const [anio, mes, dia] = iso.split('-');
    return `${dia}/${mes}/${anio}`;
  }
}
