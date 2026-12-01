import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { switchMap, of } from 'rxjs';
import { MisNegociosApi } from '../../core/api/mis-negocios-api';
import { NegocioPropioDto, NOMBRES_PAPEL } from '../../core/modelos/negocios';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { EntradaNegocio } from './entrada-negocio';
import { RouterLink } from '@angular/router';
import { SesionService } from '../../core/auth/sesion-service';

@Component({
  selector: 'app-negocios',
  imports: [MatButtonModule, CabeceraPagina, EstadoContenido, RouterLink],
  template: `<app-cabecera-pagina
      ayuda="misBarberias"
      titulo="Sus barberías"
      subtitulo="Elija dónde quiere trabajar o reservar."
    >
      @if (sesion.usuario()?.rolPlataforma === 'ADMIN_PLATAFORMA') {
        <a mat-stroked-button routerLink="/plataforma/negocios">Plataforma</a>
      }
    </app-cabecera-pagina>
    @if (negocio.avisoSelector()) {
      <app-estado-contenido tipo="aviso" [texto]="negocio.avisoSelector()" />
    }
    @if (cargando()) {
      <app-estado-contenido tipo="carga" texto="Cargando barberías…" />
    } @else if (error()) {
      <app-estado-contenido
        tipo="error"
        [texto]="error()"
        reintento="Reintentar"
        (reintentar)="cargar()"
      />
    } @else if (!filas().length) {
      <app-estado-contenido
        tipo="vacio"
        texto="Todavía no pertenece a ninguna barbería. Si recibió una invitación, ábrala desde su enlace."
      />
    } @else {
      <ul aria-label="Barberías">
        @for (fila of ordenadas(); track fila.slug) {
          <li>
            <div class="fila-negocio">
              <span class="monograma" aria-hidden="true">{{
                fila.nombre.charAt(0).toUpperCase()
              }}</span>
              <div class="datos-negocio">
                <strong>{{ fila.nombre }}</strong
                ><span>{{ papeles(fila) }}</span>
                @if (fila.slug === ultima) {
                  <small>Última usada</small>
                }
              </div>
            </div>
            <button
              mat-stroked-button
              [attr.aria-label]="'Entrar en ' + fila.nombre"
              (click)="entrar(fila)"
            >
              Entrar
            </button>
          </li>
        }
      </ul>
    }`,
  styles: `
    ul {
      padding: 0;
      list-style: none;
      border: 1px solid var(--color-linea);
      border-radius: var(--radius-tarjeta);
      background: var(--color-superficie);
    }
    li {
      display: flex;
      align-items: center;
      gap: var(--espacio-4);
      justify-content: space-between;
      min-height: var(--espacio-16);
      padding: var(--espacio-4);
    }
    li + li {
      border-top: 1px solid var(--color-linea);
    }
    .fila-negocio,
    .datos-negocio {
      display: flex;
      align-items: center;
      min-width: 0;
    }
    .fila-negocio {
      gap: var(--espacio-3);
    }
    .datos-negocio {
      align-items: flex-start;
      flex-direction: column;
    }
    .monograma {
      display: grid;
      width: var(--alto-control);
      height: var(--alto-control);
      flex: 0 0 var(--alto-control);
      place-items: center;
      border-radius: var(--radius-control);
      background: var(--color-superficie-2);
      color: var(--color-tinta);
      font: var(--fuente-seccion);
    }
    strong {
      font: var(--fuente-cuerpo-fuerte);
      overflow-wrap: anywhere;
    }
    span {
      display: block;
      color: var(--color-texto-2);
      font: var(--fuente-pequeno);
    }
    small {
      display: inline-block;
      background: var(--color-superficie-2);
      color: var(--color-principal);
      padding: var(--espacio-1) var(--espacio-2);
      border-radius: var(--radius-pildora);
      font: var(--fuente-mini);
    }
    @media (max-width: 767.98px) {
      li {
        align-items: flex-start;
      }
      li > button {
        flex: 0 0 auto;
      }
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Negocios {
  readonly sesion = inject(SesionService);
  private readonly api = inject(MisNegociosApi);
  private readonly entrada = inject(EntradaNegocio);
  private readonly destroyRef = inject(DestroyRef);
  readonly negocio = inject(NegocioActual);
  readonly filas = signal<NegocioPropioDto[]>([]);
  readonly cargando = signal(false);
  readonly error = signal('');
  readonly ultima = (() => {
    try {
      return localStorage.getItem('barberturno.ultima-barberia');
    } catch {
      return null;
    }
  })();
  readonly ordenadas = computed(() =>
    [...this.filas()].sort(
      (a, b) => Number(b.slug === this.ultima) - Number(a.slug === this.ultima),
    ),
  );
  readonly papeles = (fila: NegocioPropioDto) =>
    fila.papeles.map((papel) => NOMBRES_PAPEL[papel]).join(' y ');
  constructor() {
    this.cargar();
  }
  cargar() {
    this.cargando.set(true);
    this.error.set('');
    this.api
      .listar()
      .pipe(
        switchMap((filas) => {
          this.filas.set(filas);
          this.cargando.set(false);
          // Un aviso de revocación debe poder leerse sin volver a entrar automáticamente.
          return filas.length === 1 && !this.negocio.avisoSelector()
            ? this.entrada.entrar(filas[0])
            : of(undefined);
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        error: () => {
          this.cargando.set(false);
          this.error.set('No pudimos consultar sus barberías. Intente nuevamente.');
        },
      });
  }
  entrar(fila: NegocioPropioDto) {
    this.negocio.avisoSelector.set('');
    this.entrada.entrar(fila).pipe(takeUntilDestroyed(this.destroyRef)).subscribe();
  }
}
