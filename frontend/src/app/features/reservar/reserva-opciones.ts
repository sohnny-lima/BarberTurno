import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { Retrato } from '../../shared/retrato';
import { ReservaEscaparate } from './reserva-escaparate';
import { ReservaFoto } from './reserva-foto';
import { ReservaStore } from './reserva.store';

/** Opciones visuales; el store conserva las selecciones y las consultas existentes. */
@Component({
  selector: 'app-reserva-opciones',
  imports: [ReservaEscaparate, ReservaFoto, Retrato],
  templateUrl: './reserva-opciones.html',
  styleUrl: './reserva-opciones.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservaOpciones {
  readonly store = inject(ReservaStore);
  readonly movil = input(false);
  /** Al reprogramar, el profesional de la cita puede estar ya inactivo: sin él no hay qué mostrar. */
  readonly conEscaparate = computed(() => {
    const elegido = this.store.preferencia();
    const barberos = this.store.barberos();
    return elegido === null ? barberos.length > 0 : barberos.some((b) => b.id === elegido);
  });
}
