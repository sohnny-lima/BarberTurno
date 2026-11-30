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
import { ActivatedRoute, Router, RouterLink, UrlTree } from '@angular/router';
import { catchError, finalize, map, of } from 'rxjs';
import { NegocioPublicoApi } from '../../core/api/negocio-publico-api';
import { SesionService } from '../../core/auth/sesion-service';
import { errorCampo, mostrarErrores } from '../../shared/formulario';
import { BotonGoogle } from './boton-google';
import { ProveedoresAutenticacion } from '../../core/auth/proveedores-autenticacion';

@Component({
  selector: 'app-ingresar',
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
    BotonGoogle,
  ],
  templateUrl: './ingresar.html',
  styleUrl: './acceso.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Ingresar implements OnInit {
  private readonly sesion = inject(SesionService);
  private readonly negocioPublico = inject(NegocioPublicoApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  /** La recuperación por correo solo se ofrece si el servidor tiene un proveedor de correo configurado. */
  readonly recuperacionDisponible = toSignal(
    inject(ProveedoresAutenticacion)
      .consultar()
      .pipe(map((p) => p.recuperacionCorreo === true)),
    { initialValue: false },
  );
  readonly returnUrl = inject(ActivatedRoute).snapshot.queryParamMap.get('returnUrl');
  readonly returnUrlValidado = this.validarRetorno(this.returnUrl);
  readonly urlVolverReserva = this.reservaDeRetorno();
  /** Nombre corto de la barbería de retorno, solo para la tarjeta de contexto. */
  readonly barberiaRetorno =
    this.urlVolverReserva?.root.children['primary']?.segments[1]?.path ?? null;
  readonly nombreBarberia = signal<string | null>(null);
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly errorCampo = errorCampo;
  readonly formulario = new FormGroup({
    correo: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email],
    }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
  });
  ngOnInit() {
    if (!this.barberiaRetorno) return;
    this.negocioPublico
      .consultar(this.barberiaRetorno)
      .pipe(
        map(({ nombre }) => nombre),
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((nombre) => this.nombreBarberia.set(nombre));
  }
  private validarRetorno(retorno: string | null) {
    return retorno?.startsWith('/') && !retorno.startsWith('//') ? retorno : null;
  }
  private reservaDeRetorno(): UrlTree | null {
    if (!this.returnUrlValidado) return null;
    try {
      const segmentos = this.router.parseUrl(this.returnUrlValidado).root.children['primary']
        ?.segments;
      const esReserva =
        !!segmentos &&
        segmentos[0]?.path === 'n' &&
        segmentos[1]?.path &&
        segmentos[2]?.path === 'reservar';
      return esReserva ? this.router.parseUrl(this.returnUrlValidado) : null;
    } catch {
      return null;
    }
  }
  enviar() {
    if (this.cargando()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    this.cargando.set(true);
    this.mensaje.set('');
    this.sesion
      .login(this.formulario.getRawValue())
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: () => {
          this.formulario.controls.password.reset();
          void this.router.navigateByUrl(
            !this.sesion.debeCambiarPassword() && this.returnUrlValidado
              ? this.returnUrlValidado
              : this.sesion.inicio(),
          );
        },
        error: (error) => this.mensaje.set(mostrarErrores(this.formulario, error)),
      });
  }
}
