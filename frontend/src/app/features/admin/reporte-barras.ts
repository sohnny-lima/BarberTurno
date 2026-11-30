import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Barras nativas con el mismo nombre accesible que el desglose original. */
@Component({
  selector: 'app-reporte-barras',
  template: `<section [attr.aria-labelledby]="seccion()">
    <h2 [id]="seccion()">{{ titulo() }}</h2>
    @if (grupos().length >= 2) {
      <ul class="leyenda" [attr.aria-label]="'Leyenda de ' + titulo()">
        @for (grupo of grupos(); track grupo.id; let i = $index) {
          <li class="leyenda-item" [attr.data-serie]="(i % 5) + 1">
            <span class="marca-serie" aria-hidden="true"></span>
            <span class="leyenda-nombre">{{ grupo.nombre }}</span>
          </li>
        }
      </ul>
      @if (total() > 0) {
        <div class="barra-apilada" aria-hidden="true">
          @for (grupo of grupos(); track grupo.id; let i = $index) {
            @if (grupo.total > 0) {
              <span
                class="segmento-serie"
                [attr.data-serie]="(i % 5) + 1"
                [style.flex-grow]="grupo.total"
              ></span>
            }
          }
        </div>
      }
    }
    @for (grupo of grupos(); track grupo.id; let i = $index) {
      <div class="grupo" [attr.data-serie]="(i % 5) + 1">
        <label [for]="prefijo() + grupo.id"
          ><span class="etiqueta-grupo"
            ><span class="marca-serie" aria-hidden="true"></span>{{ grupo.nombre }}:{{ ' ' }}</span
          >
          <span class="cifra">{{ grupo.total }} de {{ total() }}</span></label
        >
        <progress [id]="prefijo() + grupo.id" [max]="total() || 1" [value]="grupo.total">
          {{ grupo.total }}
        </progress>
      </div>
    } @empty {
      <p>{{ vacio() }}</p>
    }
  </section>`,
  styleUrl: './reporte-barras.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReporteBarras {
  readonly seccion = input.required<string>();
  readonly titulo = input.required<string>();
  readonly prefijo = input.required<string>();
  readonly vacio = input.required<string>();
  readonly total = input.required<number>();
  readonly grupos = input.required<{ id: number; nombre: string; total: number }[]>();
}
