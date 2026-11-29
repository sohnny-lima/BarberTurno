import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';

@Component({
  selector: 'app-sin-acceso',
  imports: [RouterLink, MatButtonModule, CabeceraPagina, EstadoContenido],
  template: `<app-cabecera-pagina titulo="Sin acceso" />
    <app-estado-contenido tipo="aviso" texto="No tiene acceso a esta sección."
      ><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true">
        <circle cx="12" cy="12" r="9"></circle>
        <path d="M9 9l6 6M15 9l-6 6"></path>
      </svg>
      <a mat-button routerLink="/negocios">Ir a mis barberías</a></app-estado-contenido
    >`,
  styles: `
    svg {
      width: var(--icono-tamano-grande);
      height: var(--icono-tamano-grande);
      color: var(--color-texto-3);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SinAcceso {}
