import { MARCA } from '../../core/marca/marca';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { GoogleApi, validarReturnUrl } from '../../core/api/google-api';
import { SesionService } from '../../core/auth/sesion-service';
import { PendienteGoogleDto, UsuarioSesionDto } from '../../core/modelos/identidad';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { errorCampo, mostrarErrores } from '../../shared/formulario';
import { ComposicionAcceso } from '../../shared/composicion-acceso';

@Component({
  selector: 'app-acceso-google',
  imports: [
    CabeceraPagina,
    ComposicionAcceso,
    EstadoContenido,
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
  ],
  templateUrl: './acceso-google.html',
  styleUrl: './acceso.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AccesoGoogle {
  protected readonly marca = MARCA;
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly api = inject(GoogleApi);
  private readonly sesion = inject(SesionService);
  private readonly destroyRef = inject(DestroyRef);

  readonly returnUrl = validarReturnUrl(this.route.snapshot.queryParamMap.get('returnUrl'));
  readonly resultado = this.route.snapshot.queryParamMap.get('resultado');
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly pendiente = signal<PendienteGoogleDto | null>(null);
  readonly caducado = signal(false);
  readonly errorCampo = errorCampo;

  readonly completar = new FormGroup({
    telefono: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.pattern('[0-9]{9}')],
    }),
    aceptaPrivacidad: new FormControl(false, {
      nonNullable: true,
      validators: [Validators.requiredTrue],
    }),
  });
  readonly vincular = new FormGroup({
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required],
    }),
  });

  constructor() {
    this.iniciar();
  }

  get slugBarberia(): string | null {
    if (!this.returnUrl) return null;
    try {
      const segmentos = this.router.parseUrl(this.returnUrl).root.children['primary']?.segments;
      if (!segmentos || segmentos[0]?.path !== 'n') return null;
      const slug = segmentos[1]?.path;
      return slug && /^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(slug) ? slug : null;
    } catch {
      return null;
    }
  }

  get destino(): string {
    return this.returnUrl ?? this.sesion.inicio();
  }

  iniciar() {
    if (this.resultado === 'ok') {
      this.cargando.set(true);
      this.sesion
        .cargar()
        .pipe(
          takeUntilDestroyed(this.destroyRef),
          finalize(() => this.cargando.set(false)),
        )
        .subscribe({
          next: () => void this.router.navigateByUrl(this.destino),
          error: () => void this.router.navigateByUrl(this.destino),
        });
      return;
    }
    if (this.resultado === 'confirmar-vinculo' && !this.sesion.autenticado()) {
      void this.router.navigate(['/ingresar'], {
        queryParams: this.returnUrl ? { returnUrl: this.returnUrl } : {},
      });
      return;
    }
    if (
      this.resultado === 'completar' ||
      this.resultado === 'vincular' ||
      this.resultado === 'confirmar-vinculo'
    ) {
      this.cargarPendiente();
    }
  }

  cargarPendiente() {
    this.cargando.set(true);
    this.api
      .pendiente()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (pendiente) => this.pendiente.set(pendiente),
        error: (error: HttpErrorResponse) => {
          if (error.status === 404) this.caducado.set(true);
          else this.mensaje.set(mostrarErrores(new FormGroup({}), error));
        },
      });
  }

  registrarGoogle() {
    if (this.cargando() || !this.slugBarberia) return;
    this.completar.markAllAsTouched();
    if (this.completar.invalid) return;
    const datos = this.completar.getRawValue();
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .registrar(this.slugBarberia, datos)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (usuario) => this.terminar(usuario),
        error: (error) => this.mensaje.set(mostrarErrores(this.completar, error)),
      });
  }

  vincularGoogle() {
    if (this.cargando()) return;
    this.vincular.markAllAsTouched();
    if (this.vincular.invalid) return;
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .vincular(this.vincular.controls.password.value)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (usuario) => this.terminar(usuario),
        error: (error: HttpErrorResponse) => {
          const problema = error.error as Partial<{ detail: string }>;
          this.mensaje.set(problema?.detail || 'No pudimos completar la solicitud.');
        },
      });
  }

  confirmarGoogle() {
    if (this.cargando()) return;
    if (!this.sesion.autenticado()) {
      void this.router.navigate(['/ingresar'], {
        queryParams: this.returnUrl ? { returnUrl: this.returnUrl } : {},
      });
      return;
    }
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .confirmarVinculo()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (usuario) => {
          if (usuario) this.sesion.aceptarIdentidad(usuario);
          void this.router.navigateByUrl(this.destino);
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 409) {
            this.mensaje.set(
              (error.error as Partial<{ detail: string }>)?.detail ||
                'No se pudo vincular la cuenta de Google.',
            );
          } else {
            this.mensaje.set(mostrarErrores(new FormGroup({}), error));
          }
        },
      });
  }

  cancelar() {
    void this.router.navigateByUrl('/perfil');
  }

  volver() {
    void this.router.navigateByUrl(this.returnUrl ?? this.sesion.inicio());
  }

  ingresarConCorreo() {
    void this.router.navigate(['/ingresar'], {
      queryParams: this.returnUrl ? { returnUrl: this.returnUrl } : {},
    });
  }

  private terminar(usuario: UsuarioSesionDto) {
    this.sesion.aceptarIdentidad(usuario);
    void this.router.navigateByUrl(
      usuario.debeCambiarPassword ? this.sesion.inicio() : this.destino,
    );
  }
}
