import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';

@Component({
  selector: 'app-proximamente',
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
      <path d="M12 7v5l3 2"></path>
    </svg>
    <h1>{{ titulo }}</h1>
    <p>Próximamente</p>
    <a mat-stroked-button routerLink="/negocios">Ir a mis barberías</a>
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
    svg {
      width: var(--icono-tamano-grande);
      height: var(--icono-tamano-grande);
      margin-inline: auto;
      color: var(--color-texto-3);
    }
    h1,
    p {
      margin: 0;
    }
    p {
      color: var(--color-texto-2);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Proximamente {
  readonly titulo = inject(ActivatedRoute).snapshot.data['titulo'] as string;
}
