import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { BarberoDto } from '../../core/modelos/catalogo';
import { Retrato } from '../../shared/retrato';
import { ReservaStore } from './reserva.store';

/**
 * Panel con la foto y el nombre del profesional elegido. Solo ilustra la opción marcada debajo: no
 * recibe el foco ni toma decisiones. Todas las capas están montadas y cambian con transiciones, así
 * que elegir varias veces seguidas no reinicia ni acumula animaciones.
 */
@Component({
  selector: 'app-reserva-escaparate',
  imports: [Retrato],
  template: `<div class="capa" [class.activa]="store.preferencia() === null">
      <div class="equipo">
        @for (barbero of equipo(); track barbero.id) {
          <app-retrato [barbero]="barbero" />
        }
      </div>
      <div class="texto">
        <span class="nombre">Todo el equipo</span>
        <span class="detalle">Verá las horas libres de todos</span>
      </div>
    </div>
    @for (barbero of store.barberos(); track barbero.id; let indice = $index) {
      <div
        class="capa"
        [class.activa]="store.preferencia() === barbero.id"
        [class.antes]="indice < elegido()"
      >
        <app-retrato class="foto" [barbero]="barbero" />
        <div class="texto">
          <span class="nombre">{{ partes(barbero).primero }}</span>
          @if (partes(barbero).resto; as resto) {
            <span class="resto">{{ resto }}</span>
          }
          <span class="detalle">{{ barbero.especialidad }}</span>
        </div>
      </div>
    }`,
  styleUrl: './reserva-escaparate.scss',
  host: { 'aria-hidden': 'true' },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReservaEscaparate {
  readonly store = inject(ReservaStore);
  readonly equipo = computed(() => this.store.barberos().slice(0, 4));
  readonly elegido = computed(() =>
    this.store.barberos().findIndex((barbero) => barbero.id === this.store.preferencia()),
  );
  partes(barbero: BarberoDto) {
    const [primero = '', ...resto] = barbero.nombre.trim().split(/\s+/);
    return { primero, resto: resto.join(' ') };
  }
}
