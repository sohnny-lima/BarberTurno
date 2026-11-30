import { MARCA } from '../core/marca/marca';
import { Isotipo } from '../core/marca/isotipo';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Presenta las pantallas de acceso en una tarjeta centrada y adaptable. */
@Component({
  selector: 'app-composicion-acceso',
  imports: [Isotipo],
  template: `<div class="composicion" [class.registro]="registro()">
    <div class="tarjeta-acceso">
      <span class="marca-barberturno"
        ><span class="simbolo-acceso" aria-hidden="true"><app-isotipo /></span
        >{{ marca.nombre }}</span
      >
      <ng-content />
    </div>
  </div>`,
  styleUrl: './composicion-acceso.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ComposicionAcceso {
  protected readonly marca = MARCA;
  readonly registro = input(false);
}
