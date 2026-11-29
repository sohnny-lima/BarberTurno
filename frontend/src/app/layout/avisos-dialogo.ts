import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule } from '@angular/material/dialog';
import { AvisosPanel } from '../features/mis-citas/avisos-panel';
import { AvisosService } from '../core/notificaciones/avisos-service';

@Component({
  selector: 'app-avisos-dialogo',
  imports: [MatButtonModule, MatDialogModule, AvisosPanel],
  template: `
    <h2 mat-dialog-title id="titulo-dialogo-avisos">
      <span>Avisos</span
      ><span class="insignia" aria-hidden="true">{{ avisos.noLeidas() }} sin leer</span>
    </h2>
    <mat-dialog-content
      ><app-avisos-panel [mostrarEncabezado]="false" [incrustado]="true"
    /></mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Cerrar</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      h2 {
        display: flex;
        align-items: center;
        justify-content: space-between;
        gap: var(--espacio-3);
        padding-top: var(--espacio-5);
      }
      h2::before {
        display: none;
      }
      .insignia {
        font: var(--fuente-etiqueta);
        font-variant-numeric: tabular-nums;
        background: var(--color-superficie-2);
        color: var(--color-principal);
        border-radius: var(--radius-pildora);
        padding: var(--espacio-1) 10px;
      }
      mat-dialog-actions {
        border-top: 1px solid var(--color-linea);
      }
    `,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AvisosDialogo {
  readonly avisos = inject(AvisosService);
}
