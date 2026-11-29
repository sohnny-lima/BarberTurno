import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MARCA } from './marca';

/**
 * Etiqueta del sistema de diseño A que advierte cuando el nombre comercial de la plataforma es
 * provisional (V2-DA-150). Se oculta automáticamente cuando `provisional` pasa a `false`.
 */
@Component({
  selector: 'app-marca-provisional',
  template: `@if (provisional()) {
    <span class="etiqueta marca-provisional">Nombre provisional</span>
  }`,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
    }
    .marca-provisional {
      display: inline-flex;
      align-items: center;
      padding: var(--espacio-1) var(--espacio-3);
      background: var(--color-superficie-2);
      border: 1px solid var(--color-linea);
      border-radius: var(--radius-pildora);
      color: var(--color-texto-2);
      font: var(--fuente-etiqueta);
      white-space: nowrap;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MarcaProvisional {
  /** Indica si la marca actual debe mostrarse como provisional; por defecto toma `MARCA.provisional`. */
  readonly provisional = input<boolean>(MARCA.provisional);
}
