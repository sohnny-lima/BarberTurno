import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { EstadoTransicion, ReservaDto } from '../../core/modelos/reservas';
import { EstadoReservaChip } from '../../shared/estado-reserva-chip';
import { AgendaAcciones } from '../agenda/agenda-acciones';

/** Presenta el detalle como Agenda y delega las acciones en los mismos controles compartidos. */
@Component({
  selector: 'app-cita-detalle',
  imports: [MatButtonModule, CurrencyPipe, FechaLimaPipe, EstadoReservaChip, AgendaAcciones],
  templateUrl: './cita-detalle.html',
  styleUrl: './cita-detalle.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CitaDetalle {
  readonly reserva = input.required<ReservaDto>();
  readonly admin = input(false);
  readonly escritorio = input(false);
  readonly barberosDisponibles = input(false);
  readonly cerrar = output<void>();
  readonly transicion = output<EstadoTransicion>();
  readonly cancelar = output<void>();
  readonly reprogramar = output<void>();
  readonly cambios = output<void>();

  telefono(numero: string) {
    return /^\d{9}$/.test(numero) ? numero.replace(/(\d{3})(\d{3})(\d{3})/, '$1 $2 $3') : numero;
  }
}
