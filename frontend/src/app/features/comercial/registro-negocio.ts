import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { finalize, map, switchMap } from 'rxjs';
import { PlanesApi } from '../../core/api/planes-api';
import { SesionService } from '../../core/auth/sesion-service';
import { MARCA } from '../../core/marca/marca';
import { MarcaProvisional } from '../../core/marca/marca-provisional';
import { ProblemDetail } from '../../core/modelos/identidad';
import { RegistroNegocioDto } from '../../core/modelos/planes';
import { esSlug } from '../../core/negocio/slug';
import { marcarPresentado } from '../../core/notificaciones/errores-presentados';
import { ERROR_ESCRITURA_RED } from '../../core/pwa/error-red';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { errorCampo } from '../../shared/formulario';

/**
 * Propone un identificador corto (*slug*) válido a partir del nombre comercial de la barbería:
 * pasa a minúsculas, elimina tildes y diacríticos, y sustituye secuencias no alfanuméricas por guiones.
 *
 * @param nombre - Nombre de la barbería escrito por la persona.
 * @returns Identificador corto sugerido para la dirección web `/n/{slug}`.
 */
export function proponerSlugDesdeNombre(nombre: string): string {
  return nombre
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 60)
    .replace(/-+$/g, '');
}

function validarFormatoSlug(control: AbstractControl): ValidationErrors | null {
  const valor = String(control.value ?? '').trim();
  if (!valor) return null;
  return esSlug(valor) ? null : { slugFormato: true };
}

/**
 * Pantalla de alta pública para propietarios de barbería (`/registro-negocio`,
 * `docs/v2/29-saas-comercial.md` §6.2 y §7).
 *
 * Crea en un solo formulario la cuenta del dueño y su barbería en prueba gratuita de 7 días,
 * recarga la sesión autenticada mediante `SesionService.cargar()` y redirige a
 * `/n/{slug}/primeros-pasos`.
 */
@Component({
  selector: 'app-registro-negocio',
  imports: [
    CabeceraPagina,
    EstadoContenido,
    MarcaProvisional,
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
  ],
  templateUrl: './registro-negocio.html',
  styleUrl: './registro-negocio.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RegistroNegocio {
  private readonly planesApi = inject(PlanesApi);
  private readonly sesion = inject(SesionService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private slugEditadoManualmente = false;

  /** Marca central de la plataforma. */
  readonly marca = MARCA;

  /** Indica si hay un envío de registro en curso. */
  readonly cargando = signal(false);

  /** Mensaje general de error devuelto por el servidor. */
  readonly mensaje = signal('');

  /** Indica si el servidor rechazó el registro por `CORREO_DUPLICADO` para ofrecer enlace a ingresar. */
  readonly correoDuplicado = signal(false);

  /** Formulario reactivo con validaciones de experiencia de usuario (§7). */
  readonly formulario = new FormGroup({
    nombreNegocio: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(120)],
    }),
    slug: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(60), validarFormatoSlug],
    }),
    nombre: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    correo: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(254)],
    }),
    telefono: new FormControl('', {
      nonNullable: true,
      validators: [Validators.pattern(/^[0-9]{9}$/)],
    }),
    password: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required],
    }),
    aceptaTerminos: new FormControl(false, {
      nonNullable: true,
      validators: [Validators.requiredTrue],
    }),
  });

  constructor() {
    this.formulario.controls.nombreNegocio.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((nombre) => {
        if (!this.slugEditadoManualmente) {
          this.formulario.controls.slug.setValue(proponerSlugDesdeNombre(nombre), {
            emitEvent: false,
          });
        }
      });

    this.formulario.controls.slug.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((valor) => {
        this.slugEditadoManualmente = valor.trim().length > 0;
      });
  }

  /** Devuelve el mensaje de error visible para un control del formulario. */
  mensajeErrorCampo(control: AbstractControl): string {
    if (control.getError('servidor')) return String(control.getError('servidor'));
    if (control.hasError('slugFormato')) {
      return 'Use solo letras minúsculas, números y guiones simples (p. ej. barberia-central).';
    }
    return errorCampo(control);
  }

  /** Envía `POST /api/registro-negocio`, recarga la sesión y navega a `/n/{slug}/primeros-pasos`. */
  enviar(): void {
    if (this.cargando()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;

    const valores = this.formulario.getRawValue();
    const telefonoLimpio = valores.telefono.trim();
    const datos: RegistroNegocioDto = {
      nombreNegocio: valores.nombreNegocio.trim(),
      slug: valores.slug.trim(),
      nombre: valores.nombre.trim(),
      correo: valores.correo.trim(),
      ...(telefonoLimpio ? { telefono: telefonoLimpio } : {}),
      password: valores.password,
      aceptaTerminos: true,
    };

    this.cargando.set(true);
    this.mensaje.set('');
    this.correoDuplicado.set(false);

    this.planesApi
      .registrarNegocio(datos)
      .pipe(
        switchMap((respuesta) => this.sesion.cargar().pipe(map(() => respuesta))),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (respuesta) => {
          const destino = respuesta.slug || datos.slug;
          this.slugEditadoManualmente = false;
          this.formulario.reset();
          void this.router.navigate(['/n', destino, 'primeros-pasos']);
        },
        error: (error: HttpErrorResponse) => {
          this.procesarError(error);
        },
      });
  }

  private procesarError(error: HttpErrorResponse): void {
    marcarPresentado(error);
    const problema = error.error as Partial<ProblemDetail> | null;
    if (problema?.detail === ERROR_ESCRITURA_RED) {
      this.mensaje.set(ERROR_ESCRITURA_RED);
      return;
    }

    if (error.status === 400) {
      for (const detalle of problema?.errores ?? []) {
        const control = this.formulario.get(detalle.campo);
        if (control) {
          const anteriores = control.getError('servidor') as string | undefined;
          control.setErrors({
            ...control.errors,
            servidor: anteriores ? anteriores + ' ' + detalle.mensaje : detalle.mensaje,
          });
          control.markAsTouched();
        }
      }
      this.mensaje.set(problema?.detail || 'Revise los datos ingresados.');
      return;
    }

    if (error.status === 409) {
      switch (problema?.codigo) {
        case 'SLUG_DUPLICADO': {
          const detalleSlug =
            problema.detail || 'Esta dirección web ya está ocupada. Elija otra dirección.';
          this.formulario.controls.slug.setErrors({
            ...this.formulario.controls.slug.errors,
            servidor: detalleSlug,
          });
          this.formulario.controls.slug.markAsTouched();
          return;
        }
        case 'CORREO_DUPLICADO': {
          const detalleCorreo =
            problema.detail ||
            'Ya existe una cuenta con este correo. Ingrese para registrar su barbería.';
          this.correoDuplicado.set(true);
          this.formulario.controls.correo.setErrors({
            ...this.formulario.controls.correo.errors,
            servidor: detalleCorreo,
          });
          this.formulario.controls.correo.markAsTouched();
          this.mensaje.set(detalleCorreo);
          return;
        }
        case 'REGISTRO_CERRADO':
          this.mensaje.set(
            problema.detail || 'El alta de nuevas barberías está cerrada en este momento.',
          );
          return;
        case 'PRUEBA_YA_USADA':
          this.mensaje.set(
            problema.detail || 'Su cuenta ya utilizó anteriormente el periodo de prueba gratis.',
          );
          return;
      }
    }

    this.mensaje.set(
      error.status === 0 || error.status >= 500
        ? 'No pudimos completar la solicitud. Intente nuevamente.'
        : problema?.detail || 'No pudimos completar la solicitud.',
    );
  }
}
