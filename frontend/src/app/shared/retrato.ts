import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { BarberoDto } from '../core/modelos/catalogo';
import { NegocioActual } from '../core/negocio/negocio-actual';
import { iniciales } from './iniciales';

/**
 * Foto del profesional o sus iniciales (V2-DA-182). Es decorativa: el nombre siempre va escrito al
 * lado. El tamaño y la forma los decide quien lo usa.
 */
@Component({
  selector: 'app-retrato',
  template: `@if (url(); as direccion) {
      <img
        [src]="direccion"
        alt=""
        width="720"
        height="900"
        decoding="async"
        draggable="false"
        (error)="fallida.set(direccion)"
      />
    } @else {
      <span>{{ letras() }}</span>
    }`,
  styles: `
    :host {
      display: grid;
      place-items: center;
      overflow: hidden;
    }
    img {
      display: block;
      width: 100%;
      height: 100%;
      object-fit: cover;
      object-position: 50% 15%;
    }
  `,
  host: { 'aria-hidden': 'true', '[class.con-foto]': '!!url()' },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Retrato {
  private readonly negocio = inject(NegocioActual);
  readonly barbero = input.required<Pick<BarberoDto, 'id' | 'nombre' | 'foto'>>();
  /** Dirección que no se pudo cargar: una versión nueva vuelve a intentarlo. */
  readonly fallida = signal('');
  readonly letras = computed(() => iniciales(this.barbero().nombre));
  readonly url = computed(() => {
    const { id, foto } = this.barbero();
    if (!foto || !this.negocio.slug()) return null;
    const direccion = this.negocio.url(`/barberos/${id}/foto?v=${encodeURIComponent(foto)}`);
    return direccion === this.fallida() ? null : direccion;
  });
}
