import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorIntl, MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { debounceTime, finalize, Subscription } from 'rxjs';
import { ClientesApi } from '../../core/api/clientes-api';
import { ClienteResumenDto } from '../../core/modelos/clientes';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { mostrarErrores } from '../../shared/formulario';
import { ListaAdaptable } from '../../shared/lista-adaptable';
import { paginadorEspanol } from '../../shared/paginador-es';

@Component({
  selector: 'app-clientes',
  imports: [
    CabeceraPagina,
    EstadoContenido,
    ListaAdaptable,
    ReactiveFormsModule,
    RouterLink,
    FechaLimaPipe,
    MatButtonModule,
    MatButtonToggleModule,
    MatFormFieldModule,
    MatInputModule,
    MatPaginatorModule,
  ],
  providers: [{ provide: MatPaginatorIntl, useFactory: paginadorEspanol }],
  templateUrl: './clientes.html',
  styleUrl: './clientes.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Clientes {
  readonly negocio = inject(NegocioActual);
  private readonly api = inject(ClientesApi);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private peticion?: Subscription;

  readonly busqueda = new FormControl('', { nonNullable: true });
  readonly soloActivos = signal(true);
  readonly qAplicado = signal('');
  readonly filas = signal<ClienteResumenDto[]>([]);
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly pagina = signal(0);
  readonly tamano = signal(20);
  readonly total = signal(0);
  readonly tituloVacio = computed(() =>
    this.qAplicado() ? 'Sin resultados' : 'Aún no hay clientes',
  );
  readonly textoVacio = computed(() =>
    this.qAplicado()
      ? `No hay clientes que coincidan con «${this.qAplicado()}». Pruebe con otro nombre o teléfono.`
      : 'Aparecen aquí cuando reservan en su página o cuando usted registra una cita para ellos.',
  );

  constructor() {
    const params = this.route.snapshot.queryParamMap;
    const qInicial = params.get('q')?.trim() ?? '';
    const activosInicial = params.get('activos') !== 'false';
    this.busqueda.setValue(qInicial, { emitEvent: false });
    this.soloActivos.set(activosInicial);
    this.qAplicado.set(qInicial.length >= 2 ? qInicial : '');
    this.cargar();

    this.busqueda.valueChanges
      .pipe(debounceTime(300), takeUntilDestroyed(this.destroyRef))
      .subscribe((valor) => {
        const limpio = valor.trim();
        if (limpio.length === 1) return;
        if (limpio === this.qAplicado()) return;
        this.qAplicado.set(limpio);
        this.pagina.set(0);
        this.sincronizarUrl();
        this.cargar();
      });
  }

  buscar() {
    const limpio = this.busqueda.value.trim();
    if (limpio.length === 1) return;
    this.qAplicado.set(limpio);
    this.pagina.set(0);
    this.sincronizarUrl();
    this.cargar();
  }

  limpiarBusqueda() {
    this.busqueda.setValue('');
    this.buscar();
  }

  cambiarActivos(activos: boolean) {
    if (this.soloActivos() === activos) return;
    this.soloActivos.set(activos);
    this.pagina.set(0);
    this.sincronizarUrl();
    this.cargar();
  }

  paginar(evento: PageEvent) {
    this.pagina.set(evento.pageIndex);
    this.tamano.set(evento.pageSize);
    this.cargar();
  }

  cargar() {
    this.peticion?.unsubscribe();
    this.cargando.set(true);
    this.mensaje.set('');
    const q = this.qAplicado();
    this.peticion = this.api
      .listar({
        ...(q ? { q } : {}),
        activos: this.soloActivos(),
        pagina: this.pagina(),
        tamano: this.tamano(),
      })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (p) => {
          this.filas.set(p.contenido);
          this.total.set(p.totalElementos);
        },
        error: (e) => {
          this.filas.set([]);
          this.total.set(0);
          this.mensaje.set(mostrarErrores(new FormGroup({}), e));
        },
      });
  }

  formatearTelefono(numero: string) {
    return /^\d{9}$/.test(numero) ? numero.replace(/(\d{3})(\d{3})(\d{3})/, '$1 $2 $3') : numero;
  }

  private sincronizarUrl() {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: {
        q: this.qAplicado() || null,
        activos: String(this.soloActivos()),
      },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
