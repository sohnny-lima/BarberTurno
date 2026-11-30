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
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize, map } from 'rxjs';
import { AuthApi } from '../../core/api/auth-api';
import { ProveedoresAutenticacion } from '../../core/auth/proveedores-autenticacion';
import { errorCampo, mostrarErrores } from '../../shared/formulario';

@Component({
  selector: 'app-recuperar',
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
  templateUrl: './recuperar.html',
  styleUrl: './recuperar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Recuperar implements OnInit {
  /** Sin proveedor de correo la página lo explica en lugar de aparentar que envía un enlace. */
  readonly disponible = toSignal(
    inject(ProveedoresAutenticacion)
      .consultar()
      .pipe(map((p): boolean | null => p.recuperacionCorreo === true)),
    { initialValue: null },
  );
  private readonly api = inject(AuthApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);
  readonly cargando = signal(false);
  readonly solicitado = signal(false);
  readonly mensaje = signal('');
  readonly errorCampo = errorCampo;
  readonly formulario = new FormGroup({
    correo: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(254)],
    }),
  });

  ngOnInit() {
    const correo = this.ruta.snapshot.queryParamMap.get('correo');
    if (correo) this.formulario.controls.correo.setValue(correo);
  }

  enviar() {
    // Sin proveedor de correo confirmado no se solicita nada (revisión Codex 183).
    if (this.disponible() !== true || this.cargando() || this.solicitado()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .solicitarRecuperacion(this.formulario.controls.correo.value)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: () => this.solicitado.set(true),
        error: (error) => this.mensaje.set(mostrarErrores(this.formulario, error)),
      });
  }
}
