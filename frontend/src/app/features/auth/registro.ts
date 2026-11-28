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
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { ActivatedRoute, Router, RouterLink, UrlTree } from '@angular/router';
import { catchError, finalize, map, of } from 'rxjs';
import { NegocioPublicoApi } from '../../core/api/negocio-publico-api';
import { SesionService } from '../../core/auth/sesion-service';
import { confirmarPassword, errorCampo, mostrarErrores } from '../../shared/formulario';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { BotonGoogle } from './boton-google';

@Component({
  selector: 'app-registro',
  imports: [
    CabeceraPagina,
    SeccionFormulario,
    EstadoContenido,
    ComposicionAcceso,
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
    BotonGoogle,
  ],
  templateUrl: './registro.html',
  styleUrl: './acceso.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Registro implements OnInit {
  private readonly sesion = inject(SesionService);
  private readonly negocioPublico = inject(NegocioPublicoApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly negocio = inject(NegocioActual);
  private readonly retorno = inject(ActivatedRoute).snapshot.queryParamMap.get('returnUrl');
  readonly retornoValidado = this.validarRetorno(this.retorno);
  readonly slugRegistro = this.barberiaDeRetorno();
  readonly nombreBarberia = signal<string | null>(null);
  readonly papelRegistro = this.papelDeRetorno();
  readonly urlVolverReserva = this.reservaDeRetorno();
  readonly cargando = signal(false);
  readonly mensaje = signal('');
  readonly barberia = new FormControl('', {
    nonNullable: true,
    validators: [
      (control) =>
        control.value && !this.slugDesdeTexto(control.value) ? { formato: true } : null,
    ],
  });
  readonly ultimaBarberia = signal(this.leerUltimaBarberia());
  readonly errorCampo = errorCampo;
  readonly formulario = new FormGroup(
    {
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
        validators: [Validators.required, Validators.pattern('[0-9]{9}')],
      }),
      password: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
      confirmacion: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
      aceptaPrivacidad: new FormControl(false, {
        nonNullable: true,
        validators: [Validators.requiredTrue],
      }),
    },
    { validators: confirmarPassword },
  );
  ngOnInit() {
    if (!this.slugRegistro) return;
    this.negocioPublico
      .consultar(this.slugRegistro)
      .pipe(
        map(({ nombre }) => nombre),
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((nombre) => this.nombreBarberia.set(nombre));
  }
  private barberiaDeRetorno() {
    if (!this.retornoValidado) return null;
    try {
      const segmentos = this.router.parseUrl(this.retornoValidado).root.children['primary']
        ?.segments;
      if (!segmentos || segmentos[0]?.path !== 'n') return null;
      const slug = segmentos[1]?.path;
      return slug && this.esSlug(slug) ? slug : null;
    } catch {
      return null;
    }
  }
  private validarRetorno(retorno: string | null) {
    return retorno?.startsWith('/') && !retorno.startsWith('//') ? retorno : null;
  }
  private papelDeRetorno() {
    if (!this.retornoValidado) return 'PERSONAL' as const;
    try {
      return this.router.parseUrl(this.retornoValidado).queryParams['papel'] === 'cliente'
        ? ('CLIENTE' as const)
        : ('PERSONAL' as const);
    } catch {
      return 'PERSONAL' as const;
    }
  }
  private reservaDeRetorno(): UrlTree | null {
    if (!this.retornoValidado || !this.slugRegistro) return null;
    try {
      const segmentos = this.router.parseUrl(this.retornoValidado).root.children['primary']
        ?.segments;
      const esReserva =
        !!segmentos &&
        segmentos[0]?.path === 'n' &&
        segmentos[1]?.path === this.slugRegistro &&
        segmentos[2]?.path === 'reservar';
      return esReserva ? this.router.parseUrl(this.retornoValidado) : null;
    } catch {
      return null;
    }
  }
  private leerUltimaBarberia() {
    try {
      const slug = localStorage.getItem('barberturno.ultima-barberia');
      return slug && this.esSlug(slug) ? slug : null;
    } catch {
      return null;
    }
  }
  private esSlug(slug: string) {
    return /^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(slug);
  }
  slugEntrada() {
    return this.slugDesdeTexto(this.barberia.value);
  }
  private slugDesdeTexto(entrada: string) {
    const texto = entrada.trim();
    if (this.esSlug(texto)) return texto;
    try {
      const url = new URL(texto);
      if (url.protocol !== 'https:') return null;
      const segmentos = url.pathname.split('/').filter(Boolean);
      const slug = segmentos[0] === 'n' ? segmentos[1] : null;
      return slug && this.esSlug(slug) ? slug : null;
    } catch {
      return null;
    }
  }
  abrirBarberia(slug = this.slugEntrada()) {
    if (!slug || !this.esSlug(slug)) return;
    void this.router.navigate(['/n', slug, 'reservar']);
  }
  enviar() {
    if (this.cargando()) return;
    if (!this.slugRegistro) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    const { nombre, correo, telefono, password, aceptaPrivacidad } = this.formulario.getRawValue();
    const datos = { nombre, correo, telefono, password, aceptaPrivacidad };
    this.cargando.set(true);
    this.mensaje.set('');
    this.negocio.seleccionar(this.slugRegistro, this.papelRegistro);
    this.sesion
      .registrar(datos)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: () => {
          this.formulario.reset();
          void this.router.navigateByUrl(
            !this.sesion.debeCambiarPassword() && this.retornoValidado
              ? this.retornoValidado
              : this.sesion.inicio(),
          );
        },
        error: (error) => this.mensaje.set(mostrarErrores(this.formulario, error)),
      });
  }
}
