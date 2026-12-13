import {
  ChangeDetectionStrategy,
  Component,
  inject,
  Injectable,
  signal,
  DOCUMENT,
} from '@angular/core';

interface EscenaTelon {
  id: number;
  texto: string;
  visto: boolean;
}

/**
 * Telón breve para los momentos poco frecuentes de la reserva del cliente (V2-DA-183). No retrasa
 * nada: la acción ya está en marcha debajo y los toques lo atraviesan. Con «reducir movimiento» no
 * aparece, porque el contenido que anuncia también está escrito en la pantalla siguiente.
 */
@Injectable({ providedIn: 'root' })
export class TelonService {
  private readonly ventana = inject(DOCUMENT).defaultView;
  private secuencia = 0;
  private readonly actual = signal<EscenaTelon | null>(null);
  readonly escena = this.actual.asReadonly();
  mostrar(texto: string, visto = false) {
    if (this.ventana?.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;
    const id = ++this.secuencia;
    this.actual.set({ id, texto, visto });
    // Se retira por tiempo y no por «animationend»: si el navegador cancela la animación, no se queda.
    setTimeout(() => this.terminar(id), visto ? 1300 : 900);
  }
  /** Retira solo la escena que terminó: otra más reciente puede haberla sustituido. */
  private terminar(id: number) {
    if (this.actual()?.id === id) this.actual.set(null);
  }
}

@Component({
  selector: 'app-telon',
  template: `@for (escena of escenas(); track escena.id) {
    <div class="telon" [class.largo]="escena.visto" aria-hidden="true">
      @if (escena.visto) {
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor">
          <path d="M5 12.5l4.5 4.5L19 7.5" pathLength="100" />
        </svg>
      }
      <p>{{ escena.texto }}</p>
    </div>
  }`,
  styleUrl: './telon.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Telon {
  readonly servicio = inject(TelonService);
  readonly escenas = () => {
    const escena = this.servicio.escena();
    return escena ? [escena] : [];
  };
}
