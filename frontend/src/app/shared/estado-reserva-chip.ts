import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { EstadoReserva } from '../core/modelos/reservas';

export const ESTADOS_RESERVA: Record<EstadoReserva, string> = {
  PENDIENTE: 'Pendiente',
  CONFIRMADA: 'Confirmada',
  EN_ATENCION: 'En atención',
  COMPLETADA: 'Completada',
  NO_ASISTIO: 'No asistió',
  CANCELADA: 'Cancelada',
};

export const ICONOS_ESTADO_RESERVA: Record<EstadoReserva, string> = {
  PENDIENTE: '◷',
  CONFIRMADA: '✓',
  EN_ATENCION: '●',
  COMPLETADA: '✔',
  NO_ASISTIO: '!',
  CANCELADA: '✕',
};

@Component({
  selector: 'app-estado-reserva-chip',
  template: `
    <span class="chip" [attr.data-estado]="estado()">
      <span aria-hidden="true">{{ iconos[estado()] }}</span>
      <span class="texto">{{ nombres[estado()] }}</span>
    </span>
  `,
  styles: [
    `
      .chip {
        display: inline-flex;
        align-items: center;
        gap: var(--espacio-1);
        border-radius: var(--radius-pildora);
        padding: var(--espacio-1) var(--espacio-3);
        font: var(--fuente-etiqueta);
        white-space: nowrap;
      }
      [data-estado='PENDIENTE'] {
        color: var(--color-pendiente);
        background: var(--color-pendiente-fondo);
      }
      [data-estado='CONFIRMADA'] {
        color: var(--color-confirmada);
        background: var(--color-confirmada-fondo);
      }
      [data-estado='EN_ATENCION'] {
        color: var(--color-en-atencion);
        background: var(--color-en-atencion-fondo);
      }
      [data-estado='COMPLETADA'] {
        color: var(--color-completada);
        background: var(--color-completada-fondo);
      }
      [data-estado='NO_ASISTIO'] {
        color: var(--color-no-asistio);
        background: var(--color-no-asistio-fondo);
      }
      [data-estado='CANCELADA'] {
        color: var(--color-cancelada);
        background: var(--color-cancelada-fondo);
        border: 1px solid var(--color-linea-fuerte);
      }
      [data-estado='CANCELADA'] .texto {
        text-decoration: line-through;
      }
    `,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EstadoReservaChip {
  readonly estado = input.required<EstadoReserva>();
  readonly nombres = ESTADOS_RESERVA;
  readonly iconos = ICONOS_ESTADO_RESERVA;
}
