import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ReservaDto } from '../core/modelos/reservas';
import { NegocioActual } from '../core/negocio/negocio-actual';

/** Enlace público sin envío automático; las fechas se presentan siempre en Lima. */
export function enlaceWhatsApp(
  numero: string | null | undefined,
  barberia: string,
  cita?: Pick<ReservaDto, 'codigo' | 'inicio'> | null,
): string | null {
  if (!numero || !/^9[0-9]{8}$/.test(numero)) return null;
  let texto = `Hola, ${barberia}. `;
  if (cita) {
    const instante = new Date(cita.inicio);
    const fecha = new Intl.DateTimeFormat('es-PE', {
      timeZone: 'America/Lima',
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    }).format(instante);
    const hora = new Intl.DateTimeFormat('es-PE', {
      timeZone: 'America/Lima',
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    }).format(instante);
    texto += `Le escribo por mi cita ${cita.codigo} del ${fecha} a las ${hora}.`;
  }
  return `https://wa.me/51${numero}?text=${encodeURIComponent(texto)}`;
}

@Component({
  selector: 'app-contacto-whatsapp',
  imports: [MatButtonModule],
  template: `@if (enlace(); as href) {
    <a mat-stroked-button [href]="href" target="_blank" rel="noopener noreferrer">
      <svg
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <path d="M20 11.5a8.5 8.5 0 0 1-12.7 7.4L3 20l1.1-4.3A8.5 8.5 0 1 1 20 11.5Z" />
        <path d="M8 7.5c-.8 2.7 2.8 6.3 5.5 7l1.5-2-2-1-1 1c-1.4-.6-2.4-1.6-3-3l1-1-1-2Z" />
      </svg>
      Escribir por WhatsApp
      <span class="sr-only">(se abre en otra pestaña)</span>
    </a>
  }`,
  styles: `
    :host {
      display: contents;
    }
    svg {
      width: var(--icono-tamano);
      height: var(--icono-tamano);
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContactoWhatsApp {
  private readonly negocio = inject(NegocioActual);
  readonly cita = input<Pick<ReservaDto, 'codigo' | 'inicio'> | null>(null);
  readonly enlace = computed(() =>
    enlaceWhatsApp(
      this.negocio.parametros()?.whatsappPublico,
      this.negocio.nombre() ?? '',
      this.cita(),
    ),
  );
}
