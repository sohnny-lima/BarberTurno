import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';

@Component({
  selector: 'app-sin-acceso',
  imports: [RouterLink, MatButtonModule],
  template: `<section class="tarjeta estado-vacio" role="status">
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      stroke-linecap="round"
      stroke-linejoin="round"
      aria-hidden="true"
    >
      <circle cx="12" cy="12" r="9"></circle>
      <path d="M9 9l6 6M15 9l-6 6"></path>
    </svg>
    <h1>Sin acceso</h1>
    <p>No tiene acceso a esta sección.</p>
    <a mat-button routerLink="/negocios">Ir a mis barberías</a>
  </section>`,
  styles: `
    .estado-vacio {
      display: grid;
      justify-items: center;
      gap: var(--espacio-3);
      max-width: 440px;
      margin: var(--espacio-5) auto;
      text-align: center;
    }
    .estado-vacio svg {
      width: var(--icono-tamano-grande);
      height: var(--icono-tamano-grande);
      color: var(--color-texto-3);
    }
    .estado-vacio h1,
    .estado-vacio p {
      margin: 0;
    }
    .estado-vacio p {
      color: var(--color-texto-2);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SinAcceso {}
