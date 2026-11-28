import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Presenta las pantallas de acceso en una tarjeta centrada y adaptable. */
@Component({
  selector: 'app-composicion-acceso',
  template: `<div class="composicion" [class.registro]="registro()">
    <div class="tarjeta-acceso">
      <span class="marca-barberturno">BarberTurno</span>
      <ng-content />
    </div>
  </div>`,
  styleUrl: './composicion-acceso.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ComposicionAcceso {
  readonly registro = input(false);
}
