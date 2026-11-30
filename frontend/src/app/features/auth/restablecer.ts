import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { SeccionFormulario } from '../../shared/seccion-formulario';
import { EstadoContenido } from '../../shared/estado-contenido';
import { ComposicionAcceso } from '../../shared/composicion-acceso';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { confirmarPassword, errorCampo, mostrarErrores } from '../../shared/formulario';

@Component({
  selector: 'app-restablecer',
  imports: [
    CabeceraPagina,
    SeccionFormulario,
    EstadoContenido,
    ComposicionAcceso,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
  ],
  templateUrl: './restablecer.html',
  styleUrl: './restablecer.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Restablecer implements OnInit {
  private readonly api = inject(AuthApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  private token: string | null = null;
  readonly estado = signal<'validando' | 'valido' | 'invalido' | 'exito' | 'error'>('validando');
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly errorCampo = errorCampo;
  readonly formulario = new FormGroup(
    {
      password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
      confirmacion: new FormControl('', {
        nonNullable: true,
        validators: [Validators.required],
      }),
    },
    { validators: confirmarPassword },
  );

  ngOnInit() {
    this.token = this.ruta.snapshot.fragment;
    window.history.replaceState(
      window.history.state,
      '',
      window.location.pathname + window.location.search,
    );
    if (!this.token || !/^[A-Za-z0-9_-]{43}$/.test(this.token)) {
      this.estado.set('invalido');
      return;
    }
    this.api
      .validarRecuperacion(this.token)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => this.estado.set('valido'),
        error: (error: HttpErrorResponse) => {
          if ((error.error as { codigo?: string } | null)?.codigo === 'ENLACE_NO_VALIDO') {
            this.estado.set('invalido');
          } else {
            this.estado.set('error');
          }
        },
      });
  }

  enviar() {
    if (this.cargando() || this.estado() !== 'valido' || !this.token) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .confirmarRecuperacion(this.token, this.formulario.controls.password.value)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: () => {
          this.formulario.reset();
          this.estado.set('exito');
        },
        error: (error: HttpErrorResponse) => {
          if ((error.error as { codigo?: string } | null)?.codigo === 'ENLACE_NO_VALIDO') {
            this.estado.set('invalido');
          } else {
            this.mensaje.set(mostrarErrores(this.formulario, error));
          }
        },
      });
  }
}
