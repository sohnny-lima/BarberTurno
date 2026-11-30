import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatButtonModule } from '@angular/material/button';
import { MatRadioModule } from '@angular/material/radio';
import { NegocioPropioDto, NOMBRES_PAPEL, Papel } from '../../core/modelos/negocios';

@Component({
  selector: 'app-papel-dialogo',
  imports: [MatDialogModule, MatButtonModule, MatRadioModule],
  template: `<h2 mat-dialog-title>¿Cómo quiere entrar en {{ negocio.nombre }}?</h2>
    <mat-dialog-content
      ><mat-radio-group
        aria-label="Papel en la barbería"
        [value]="papel()"
        (change)="papel.set($event.value)"
      >
        <mat-radio-button value="PERSONAL" [class.opcion-elegida]="papel() === 'PERSONAL'">
          <span class="opcion-texto">
            <strong>Como personal ({{ nombres[negocio.rol] }})</strong>
            <small>Agenda y gestión según sus permisos.</small>
          </span>
          @if (papel() === 'PERSONAL') {
            <span class="marca-elegida" aria-hidden="true">✓</span>
          }
        </mat-radio-button>
        <mat-radio-button value="CLIENTE" [class.opcion-elegida]="papel() === 'CLIENTE'">
          <span class="opcion-texto">
            <strong>Como cliente</strong>
            <small>Reservar y ver sus citas.</small>
          </span>
          @if (papel() === 'CLIENTE') {
            <span class="marca-elegida" aria-hidden="true">✓</span>
          }
        </mat-radio-button>
      </mat-radio-group></mat-dialog-content
    >
    <mat-dialog-actions align="end"
      ><button mat-button mat-dialog-close>Cancelar</button
      ><button mat-flat-button [mat-dialog-close]="papel()">Entrar</button></mat-dialog-actions
    >`,
  styles: `
    mat-radio-group {
      display: grid;
      gap: var(--espacio-3);
    }
    mat-radio-button {
      width: 100%;
      min-height: var(--alto-control);
      border: 1px solid var(--color-borde-control);
      border-radius: var(--radius-control);
      padding-inline: var(--espacio-3);
    }
    mat-radio-button.opcion-elegida {
      border: 2px solid var(--color-seleccion-borde);
      background: var(--color-seleccion-fondo);
    }
    .opcion-texto {
      display: inline-flex;
      flex-direction: column;
    }
    .marca-elegida {
      float: right;
      color: var(--color-tinta);
      font: var(--fuente-cuerpo-fuerte);
    }
    small {
      display: block;
      color: var(--color-texto-2);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PapelDialogo {
  readonly negocio = inject<NegocioPropioDto>(MAT_DIALOG_DATA);
  readonly nombres = NOMBRES_PAPEL;
  readonly papel = signal<Papel>('PERSONAL');
}
