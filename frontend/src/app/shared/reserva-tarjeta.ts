import { NegocioActual } from '../core/negocio/negocio-actual';
import { CurrencyPipe } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { ReservaDto } from '../core/modelos/reservas';
import { FechaLimaPipe } from '../core/tiempo/fecha-lima-pipe';
import { fechaPresentacion } from './fecha-presentacion';
import { EstadoReservaChip } from './estado-reserva-chip';
import { contenidoIcs, enlaceGoogleCalendar, EventoCita } from './calendario-cita';
import { ContactoWhatsApp } from './contacto-whatsapp';

@Component({
  selector: 'app-reserva-tarjeta',
  imports: [
    CurrencyPipe,
    FechaLimaPipe,
    MatButtonModule,
    RouterLink,
    EstadoReservaChip,
    ContactoWhatsApp,
  ],
  templateUrl: './reserva-tarjeta.html',
  styleUrl: './reserva-tarjeta.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservaTarjeta {
  readonly negocio = inject(NegocioActual);
  readonly reserva = input.required<ReservaDto>();
  readonly tique = input(false);
  readonly fecha = (instante: string, formato: 'larga' | 'dia' | 'numero' | 'mes' = 'larga') =>
    fechaPresentacion(instante, formato).toLocaleLowerCase('es-PE').replace(/\.$/, '');
  /** Instante fijo para pruebas; sin él, la tarjeta usa un reloj de presentación que avanza cada 30 s. */
  readonly ahora = input<number | null>(null);
  private readonly reloj = signal(Date.now());
  private readonly instante = computed(() => this.ahora() ?? this.reloj());
  constructor() {
    const intervalo = setInterval(() => this.reloj.set(Date.now()), 30_000);
    inject(DestroyRef).onDestroy(() => clearInterval(intervalo));
  }
  readonly cancelar = output<ReservaDto>();
  // Solo decide si mostrar una explicación. Las acciones obedecen siempre al DTO.
  readonly mostrarAyuda = computed(() => {
    const r = this.reserva();
    return (
      !r.permisos.reprogramar &&
      !r.permisos.cancelar &&
      ['PENDIENTE', 'CONFIRMADA'].includes(r.estado) &&
      Date.parse(r.inicio) > this.instante()
    );
  });
  /**
   * Evento para el calendario personal: solo en la tarjeta destacada y para citas futuras que siguen
   * vigentes (pendientes o confirmadas). El cliente decide si lo guarda; aquí no se sincroniza nada.
   */
  readonly evento = computed<EventoCita | null>(() => {
    const r = this.reserva();
    if (!this.tique() || !['PENDIENTE', 'CONFIRMADA'].includes(r.estado)) return null;
    if (Date.parse(r.inicio) <= this.instante()) return null;
    const negocio = this.negocio.nombre();
    return {
      uid: r.codigo,
      titulo: negocio ? `${r.servicio.nombre} · ${negocio}` : r.servicio.nombre,
      inicio: r.inicio,
      fin: r.fin,
      detalle: [
        `Código ${r.codigo}.`,
        `Profesional: ${r.barbero.nombre}.`,
        'Pago presencial en la barbería.',
      ].join('\n'),
    };
  });
  readonly enlaceGoogle = enlaceGoogleCalendar;
  /** Descarga el evento como archivo .ics, sin enviarlo a ningún servicio. */
  descargarIcs(evento: EventoCita) {
    const url = URL.createObjectURL(
      new Blob([contenidoIcs(evento, new Date(this.instante()))], {
        type: 'text/calendar;charset=utf-8',
      }),
    );
    const enlace = document.createElement('a');
    enlace.href = url;
    enlace.download = `cita-${evento.uid}.ics`;
    enlace.click();
    setTimeout(() => URL.revokeObjectURL(url));
  }
}
