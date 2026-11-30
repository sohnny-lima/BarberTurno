import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { SuscripcionApi } from '../../core/api/suscripcion-api';
import { SuscripcionDto } from '../../core/modelos/suscripcion';
import { NegocioActual } from '../../core/negocio/negocio-actual';

@Component({
  selector: 'app-aviso-suscripcion',
  imports: [RouterLink],
  template: `@if (aviso(); as plan) {
    <aside class="aviso" [class.riesgo]="plan.estado === 'VENCIDA'" role="status">
      <span>{{ texto(plan) }}</span>
      <a [routerLink]="enlacePlan()">Su plan</a>
    </aside>
  }`,
  styles: `
    :host {
      display: block;
    }
    .aviso {
      display: flex;
      align-items: center;
      justify-content: space-between;
      flex-wrap: wrap;
      gap: var(--espacio-2) var(--espacio-4);
      padding: var(--espacio-2) var(--espacio-4);
      background: var(--color-aviso-fondo);
      color: var(--color-aviso-texto);
    }
    .aviso.riesgo {
      background: var(--color-error-fondo);
      color: var(--color-error-texto);
    }
    a {
      min-height: var(--alto-control);
      display: inline-flex;
      align-items: center;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AvisoSuscripcion {
  private readonly api = inject(SuscripcionApi);
  private readonly negocio = inject(NegocioActual);
  private readonly destroyRef = inject(DestroyRef);
  private readonly consultados = new Set<string>();
  private readonly respuestas = new Map<string, SuscripcionDto | null>();
  readonly aviso = signal<SuscripcionDto | null>(null);

  constructor() {
    effect(() => {
      const slug = this.negocio.slug();
      const esAdmin = this.negocio.rol() === 'ADMIN' && this.negocio.papel() === 'PERSONAL';
      this.aviso.set(null);
      if (!slug || !esAdmin) return;
      if (this.consultados.has(slug)) {
        this.aviso.set(this.respuestas.get(slug) ?? null);
        return;
      }
      this.consultados.add(slug);
      this.api
        .consultar()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({
          next: (suscripcion) => {
            const mostrar =
              ((suscripcion.estado === 'EN_PRUEBA' || suscripcion.estado === 'ACTIVA') &&
                (suscripcion.diasRestantes ?? 99) <= 3) ||
              suscripcion.estado === 'EN_GRACIA' ||
              suscripcion.estado === 'VENCIDA';
            const respuesta = mostrar ? suscripcion : null;
            this.respuestas.set(slug, respuesta);
            if (
              this.negocio.slug() === slug &&
              this.negocio.rol() === 'ADMIN' &&
              this.negocio.papel() === 'PERSONAL'
            )
              this.aviso.set(respuesta);
          },
          error: () => {
            this.respuestas.set(slug, null);
            this.consultados.delete(slug);
          },
        });
    });
  }

  enlacePlan() {
    return this.negocio.enlace('plan');
  }

  texto(plan: SuscripcionDto) {
    if (plan.estado === 'EN_PRUEBA') return `Su prueba termina en ${plan.diasRestantes ?? 0} días.`;
    if (plan.estado === 'ACTIVA')
      return `Su mensualidad vence en ${plan.diasRestantes ?? 0} días; renueve para no pasar a solo lectura.`;
    if (plan.estado === 'EN_GRACIA') return 'Hay un pago pendiente de confirmación.';
    return 'La suscripción venció. El panel está en solo lectura.';
  }
}
