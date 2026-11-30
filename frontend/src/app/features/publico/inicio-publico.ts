import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';
import { catchError, finalize, map, of, Subscription } from 'rxjs';
import { NegocioPublicoApi } from '../../core/api/negocio-publico-api';
import { esSlug, slugDesdeTexto } from '../../core/negocio/slug';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { ComposicionAcceso } from '../../shared/composicion-acceso';

interface BarberiaRecordada {
  slug: string;
  nombre: string;
  ruta: string[];
}

const ERROR_NO_ENCONTRADA = 'No encontramos esa barbería. Revise el enlace que le dieron.';
const ERROR_RED = 'No pudimos consultar la barbería. Intente nuevamente.';

/**
 * Portada pública de la aplicación para visitantes sin sesión iniciada (`/`).
 *
 * Permite volver a la última barbería visitada, abrir una barbería mediante su enlace o nombre
 * corto sin exponer un directorio público, o acceder a las pantallas de ingreso y registro.
 */
@Component({
  selector: 'app-inicio-publico',
  imports: [
    CabeceraPagina,
    ComposicionAcceso,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    RouterLink,
  ],
  templateUrl: './inicio-publico.html',
  styleUrl: './inicio-publico.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InicioPublico implements OnInit {
  private readonly negocioPublico = inject(NegocioPublicoApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private peticionBusqueda?: Subscription;

  /** Última barbería guardada en el navegador si sigue disponible públicamente. */
  readonly ultimaBarberia = signal<BarberiaRecordada | null>(null);

  /** Indica si hay una consulta de búsqueda de barbería en curso. */
  readonly buscando = signal(false);

  /** Mensaje de error asociado al campo de búsqueda de barbería. */
  readonly errorBarberia = signal(ERROR_NO_ENCONTRADA);

  /** Campo de entrada para el enlace completo o el nombre corto de la barbería. */
  readonly barberia = new FormControl('', { nonNullable: true });

  ngOnInit(): void {
    const slug = this.leerUltimaBarberia();
    if (!slug) return;
    this.negocioPublico
      .consultar(slug)
      .pipe(
        map((negocio) => {
          const destino = negocio.slug || slug;
          return {
            slug: destino,
            nombre: negocio.nombre,
            ruta: ['/n', destino, 'reservar'],
          };
        }),
        catchError(() => of(null)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((barberia) => this.ultimaBarberia.set(barberia));
  }

  /**
   * Valida el enlace o nombre corto escrito, consulta la barbería pública cancelando cualquier
   * petición previa en vuelo y navega a su página de reserva si existe.
   */
  buscar(): void {
    this.barberia.markAsTouched();
    const slug = slugDesdeTexto(this.barberia.value);
    if (!slug) {
      this.peticionBusqueda?.unsubscribe();
      this.buscando.set(false);
      this.errorBarberia.set(ERROR_NO_ENCONTRADA);
      this.barberia.setErrors({ noEncontrada: true });
      return;
    }
    this.peticionBusqueda?.unsubscribe();
    this.buscando.set(true);
    this.barberia.setErrors(null);
    this.peticionBusqueda = this.negocioPublico
      .consultar(slug)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.buscando.set(false)),
      )
      .subscribe({
        next: (negocio) => {
          const destino = negocio.slug || slug;
          this.guardarUltimaBarberia(destino);
          void this.router.navigate(['/n', destino, 'reservar']);
        },
        error: (error: HttpErrorResponse) => {
          if (error.status === 404) {
            this.errorBarberia.set(ERROR_NO_ENCONTRADA);
            this.barberia.setErrors({ noEncontrada: true });
          } else {
            this.errorBarberia.set(ERROR_RED);
            this.barberia.setErrors({ red: true });
          }
          this.barberia.markAsTouched();
        },
      });
  }

  private leerUltimaBarberia(): string | null {
    try {
      const slug = localStorage.getItem('barberturno.ultima-barberia');
      return slug && esSlug(slug) ? slug : null;
    } catch {
      return null;
    }
  }

  private guardarUltimaBarberia(slug: string): void {
    try {
      localStorage.setItem('barberturno.ultima-barberia', slug);
    } catch {
      /* Almacenamiento opcional en el navegador. */
    }
  }
}
