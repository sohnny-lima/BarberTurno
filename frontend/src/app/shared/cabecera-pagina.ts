import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
} from '@angular/core';
import { TituloPagina } from './titulo-pagina';
import { Ayuda } from './ayuda';
import { PantallaAyuda } from '../core/ayuda/ayuda-textos';

/** Un único h1 accesible; la barra móvil puede repetirlo solo como texto visual. */
@Component({
  selector: 'app-cabecera-pagina',
  imports: [Ayuda],
  template: `<header [class.titulo-movil]="ocultarEnMovil()">
    <div>
      <h1 [class.titulo-secundario]="tituloSecundario()">{{ titulo() }}</h1>
      @if (subtitulo()) {
        <p>{{ subtitulo() }}</p>
      }
    </div>
    <div class="accion"><ng-content /></div>
    @if (ayuda(); as pantalla) {
      <bt-ayuda [pantalla]="pantalla" />
    }
  </header>`,
  styleUrl: './cabecera-pagina.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CabeceraPagina {
  readonly ayuda = input<PantallaAyuda>();
  readonly titulo = input.required<string>();
  readonly tituloSecundario = input(false);
  /** Nombre breve en la barra móvil; el h1 conserva el título completo. */
  readonly tituloBarra = input('');
  readonly subtitulo = input('');
  readonly ocultarEnMovil = input(true);
  constructor() {
    const barra = inject(TituloPagina);
    effect(() => barra.texto.set(this.tituloBarra() || this.titulo()));
    inject(DestroyRef).onDestroy(() => {
      if (barra.texto() === (this.tituloBarra() || this.titulo())) barra.texto.set(null);
    });
  }
}
