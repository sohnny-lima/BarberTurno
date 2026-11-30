import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, Input, OnInit, signal } from '@angular/core';
import { validarReturnUrl } from '../../core/api/google-api';
import { ProveedoresAutenticacion } from '../../core/auth/proveedores-autenticacion';

@Component({
  selector: 'app-boton-google',
  template: `
    @if (navegadorInterno && habilitado()) {
      <p class="aviso-navegador-interno" role="status">
        Para continuar con Google, abra este enlace en Chrome o use su correo.
      </p>
    } @else if (habilitado()) {
      <a class="boton-google" [href]="urlGoogle" rel="nofollow">
        <svg class="logo-google" viewBox="0 0 18 18" width="18" height="18" aria-hidden="true">
          <path
            fill="#4285F4"
            d="M17.64 9.2c0-.63-.06-1.23-.16-1.81H9v3.42h4.84a4.14 4.14 0 0 1-1.8 2.71v2.27h2.91c1.7-1.57 2.69-3.88 2.69-6.59Z"
          />
          <path
            fill="#34A853"
            d="M9 18c2.43 0 4.47-.8 5.96-2.21l-2.91-2.27c-.81.55-1.84.87-3.05.87a5.4 5.4 0 0 1-5.09-3.77H.92v2.34A9 9 0 0 0 9 18Z"
          />
          <path
            fill="#FBBC05"
            d="M3.91 10.62A5.41 5.41 0 0 1 3.62 9c0-.56.1-1.11.29-1.62V5.04H.92A9 9 0 0 0 0 9c0 1.45.35 2.82.92 4.04l2.99-2.42Z"
          />
          <path
            fill="#EA4335"
            d="M9 3.61c1.32 0 2.5.45 3.44 1.34l2.58-2.58A8.65 8.65 0 0 0 9 0 9 9 0 0 0 .92 5.04l2.99 2.34A5.4 5.4 0 0 1 9 3.61Z"
          />
        </svg>
        <span>Continuar con Google</span>
      </a>
      <p class="separador-google">o con su correo</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .boton-google {
      display: flex;
      align-items: center;
      justify-content: center;
      gap: var(--espacio-2);
      width: 100%;
      min-height: var(--alto-accion);
      border: 1px solid var(--color-borde-control);
      border-radius: var(--radius-pildora);
      background: var(--color-superficie);
      color: var(--color-tinta);
      font: var(--fuente-boton);
      text-decoration: none;
    }
    .logo-google {
      flex: 0 0 18px;
    }
    .aviso-navegador-interno {
      margin: 0;
      color: var(--color-texto-2);
      font: var(--fuente-pequeno);
      text-align: center;
    }
    .separador-google {
      margin: var(--espacio-3) 0 0;
      color: var(--color-texto-2);
      font: var(--fuente-pequeno);
      text-align: center;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BotonGoogle implements OnInit {
  private readonly proveedores = inject(ProveedoresAutenticacion);
  private readonly document = inject(DOCUMENT);
  readonly habilitado = signal(false);

  @Input() returnUrl: string | null = null;

  readonly navegadorInterno = this.esNavegadorInterno();

  ngOnInit() {
    this.proveedores
      .consultar()
      .subscribe((proveedores) => this.habilitado.set(proveedores.google));
  }

  get urlGoogle() {
    const retorno = validarReturnUrl(this.returnUrl);
    const actual = validarReturnUrl(
      this.document.location?.pathname + this.document.location?.search,
    );
    return `/oauth2/authorization/google?returnUrl=${encodeURIComponent(retorno ?? actual ?? '/')}`;
  }

  private esNavegadorInterno() {
    const navegador = this.document.defaultView?.navigator.userAgent ?? '';
    return /Instagram|FBAN|FBAV|WhatsApp/i.test(navegador);
  }
}
