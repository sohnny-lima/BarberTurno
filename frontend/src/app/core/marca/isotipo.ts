import { ChangeDetectionStrategy, Component } from '@angular/core';

/**
 * Isotipo de BarberIA: monograma «B» de trazo continuo que hereda el color del contenedor (`currentColor`).
 * Es decorativo: quien lo use pone el nombre de la marca en texto al lado o en una etiqueta accesible.
 */
@Component({
  selector: 'app-isotipo',
  template: `<svg
    viewBox="0 0 24 24"
    width="60%"
    height="60%"
    fill="none"
    stroke="currentColor"
    stroke-width="2.4"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path d="M8 5v14M8 5h4.75a3.25 3.25 0 0 1 0 6.5H8M8 11.5h5.75a3.75 3.75 0 0 1 0 7.5H8" />
  </svg>`,
  styles: ':host { display: contents; }',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Isotipo {}
