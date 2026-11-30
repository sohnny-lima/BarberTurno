import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { Red } from './red';
import { Actualizaciones } from './actualizaciones';

@Component({
  selector: 'app-avisos-pwa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="avisos" role="status" aria-live="polite">
      @if (red.sinConexion()) {
        <p class="aviso aviso-advertencia">
          Sin conexión. Lo que ve puede no estar actualizado; no se guardará ningún cambio hasta que
          vuelva la conexión.
        </p>
      } @else if (red.recuperada()) {
        <p class="aviso aviso-exito">
          Conexión restablecida. Puede volver a consultar o repetir su acción.
        </p>
      }
      @if (version.disponible() || version.irrecuperable()) {
        <p
          class="aviso"
          [class.aviso-advertencia]="version.irrecuperable()"
          [class.aviso-info]="!version.irrecuperable()"
        >
          {{
            version.irrecuperable()
              ? 'Es necesario recargar la aplicación para continuar.'
              : 'Hay una versión nueva.'
          }}
          <button type="button" [disabled]="version.activando()" (click)="version.actualizar()">
            {{ version.irrecuperable() ? 'Recargar' : 'Actualizar' }}
          </button>
        </p>
      }
      @if (version.error()) {
        <p class="aviso aviso-error">{{ version.error() }}</p>
      }
    </div>
  `,
  styles: `
    :host {
      display: block;
      position: sticky;
      top: var(--borde-sup);
      z-index: 1100;
    }
    .avisos {
      pointer-events: none;
    }
    p {
      margin: 0;
      padding: var(--espacio-3) var(--espacio-4);
      border-radius: 0;
      font: var(--fuente-pequeno-fuerte);
      pointer-events: auto;
    }
    button {
      min-height: var(--alto-control);
      padding: var(--espacio-2) var(--espacio-4);
      margin-inline-start: var(--espacio-2);
      background: var(--color-principal);
      color: var(--color-sobre-principal);
      font: var(--fuente-boton);
      border: 0;
      border-radius: var(--radius-pildora);
      cursor: pointer;
    }
    button:not(:disabled):hover {
      background: var(--color-principal-hover);
    }
    button:not(:disabled):active {
      background: var(--color-principal-activo);
    }
    button:focus-visible {
      outline: 3px solid var(--color-foco);
      outline-offset: 2px;
    }
  `,
})
export class AvisosPwa {
  readonly red = inject(Red);
  readonly version = inject(Actualizaciones);
}
