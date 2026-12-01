import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  ElementRef,
  inject,
  input,
  signal,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { SesionService } from '../core/auth/sesion-service';
import { PantallaAyuda, RolAyuda, textoAyuda } from '../core/ayuda/ayuda-textos';
import { NegocioActual } from '../core/negocio/negocio-actual';

let secuencia = 0;
/** Ayuda voluntaria en línea, sin persistencia ni cambios en los permisos de la pantalla. */
@Component({
  selector: 'bt-ayuda',
  imports: [MatButtonModule, RouterLink],
  template: `@if (texto(); as contenido) {
    <button
      #boton
      mat-stroked-button
      type="button"
      class="boton-ayuda"
      [attr.aria-expanded]="abierta()"
      [attr.aria-controls]="panelId"
      (click)="abierta.set(!abierta())"
    >
      <svg
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-linecap="round"
        stroke-linejoin="round"
        aria-hidden="true"
      >
        <circle cx="12" cy="12" r="9" />
        <path d="M9.5 9a2.5 2.5 0 1 1 4 2c-1 .6-1.5 1-1.5 2M12 16h.01" /></svg
      >Ayuda
    </button>
    <section
      class="tarjeta panel-ayuda"
      [id]="panelId"
      [hidden]="!abierta()"
      [attr.aria-labelledby]="panelId + '-titulo'"
    >
      <h2 [id]="panelId + '-titulo'">Cómo usar esta pantalla</h2>
      <ul>
        @for (punto of contenido.puntos; track punto) {
          <li>{{ punto }}</li>
        }
      </ul>
      @if (contenido.enlace; as enlace) {
        <a
          [routerLink]="enlace.negocio ? negocio.ruta(enlace.ruta) : enlace.ruta"
          [queryParams]="
            enlace.negocio && negocio.papel() === 'CLIENTE' ? { papel: 'cliente' } : null
          "
          >{{ enlace.texto }}</a
        >
      }
    </section>
  }`,
  styleUrl: './ayuda.scss',
  host: { '(keydown.escape)': 'cerrar($event)', '(document:keydown.escape)': 'cerrar($event)' },
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Ayuda {
  readonly pantalla = input.required<PantallaAyuda>();
  readonly negocio = inject(NegocioActual);
  private readonly sesion = inject(SesionService);
  private readonly boton = viewChild('boton', { read: ElementRef<HTMLButtonElement> });
  readonly panelId = `bt-ayuda-${++secuencia}`;
  readonly abierta = signal(false);
  readonly rol = computed<RolAyuda>(() => {
    if (
      this.pantalla() === 'plataforma' &&
      this.sesion.usuario()?.rolPlataforma === 'ADMIN_PLATAFORMA'
    )
      return 'ADMIN_PLATAFORMA';
    const usuario = this.negocio.usuario();
    if (usuario?.rol === 'CLIENTE') return 'CLIENTE';
    if (usuario?.rolNegocio) return usuario.rolNegocio;
    if (usuario?.rol === 'BARBERO') return 'BARBERO';
    if (usuario?.rol === 'ADMIN') return 'VISITANTE';
    if (this.sesion.usuario()?.rolPlataforma === 'ADMIN_PLATAFORMA') return 'ADMIN_PLATAFORMA';
    return this.sesion.usuario() ? 'CLIENTE' : 'VISITANTE';
  });
  readonly texto = computed(() => textoAyuda(this.pantalla(), this.rol()));
  constructor() {
    effect(() => {
      this.pantalla();
      this.rol();
      this.negocio.slug();
      this.abierta.set(false);
    });
  }
  cerrar(evento: Event) {
    if (!this.abierta()) return;
    evento.stopPropagation();
    this.abierta.set(false);
    this.boton()?.nativeElement.focus();
  }
}
