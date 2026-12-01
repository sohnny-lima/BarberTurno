import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { finalize, Subscription } from 'rxjs';
import { ClientesApi } from '../core/api/clientes-api';
import { ReservasApi } from '../core/api/reservas-api';
import { ClienteDto, NotaEquipoDto } from '../core/modelos/clientes';
import { NegocioActual } from '../core/negocio/negocio-actual';
import { FechaLimaPipe } from '../core/tiempo/fecha-lima-pipe';
import { mostrarErrores } from './formulario';

/** Editor común: su presencia y capacidad proceden del DTO, sin calcular roles en el cliente. */
@Component({
  selector: 'app-nota-equipo',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    FechaLimaPipe,
  ],
  template: `
    <section class="tarjeta" aria-label="Nota para el equipo" [attr.aria-busy]="guardando()">
      <h3>Nota para el equipo</h3>
      <p class="privacidad">
        Solo la ve el equipo de {{ negocio.nombre() }}. Anote preferencias de servicio; no registre
        datos de salud ni otros datos sensibles.
      </p>
      @if (datos().puedeAnotar && !negocio.soloLectura()) {
        <form [formGroup]="formulario" (ngSubmit)="guardar()">
          <mat-form-field appearance="outline" subscriptSizing="dynamic">
            <mat-label>Nota para el equipo</mat-label>
            <textarea
              matInput
              formControlName="texto"
              maxlength="500"
              rows="4"
              [readonly]="guardando()"
            ></textarea>
            <mat-hint align="end">{{ formulario.controls.texto.value.length }}/500</mat-hint>
            <mat-error>{{
              formulario.controls.texto.getError('servidor') ||
                'La nota admite hasta 500 caracteres.'
            }}</mat-error>
          </mat-form-field>
          <div class="acciones">
            <button mat-button type="button" (click)="cancelar()" [disabled]="guardando()">
              Cancelar
            </button>
            <button mat-stroked-button type="submit" [disabled]="guardando() || formulario.invalid">
              {{ guardando() ? 'Guardando…' : 'Guardar nota' }}
            </button>
          </div>
        </form>
      } @else {
        <p class="texto-nota">{{ datos().notaEquipo || 'Sin nota para el equipo.' }}</p>
      }
      @if (datos().notaActualizadaEn; as fecha) {
        <p class="fecha">Actualizada: {{ fecha | fechaLima }}</p>
      }
      @if (error()) {
        <p class="aviso aviso-error" role="alert">{{ error() }}</p>
      }
      @if (guardado()) {
        <p role="status">Nota guardada.</p>
      }
    </section>
  `,
  styles: `
    :host {
      display: block;
      min-width: 0;
    }
    .tarjeta {
      display: grid;
      gap: var(--espacio-3);
    }
    h3,
    p {
      margin: 0;
    }
    .privacidad,
    .fecha {
      font: var(--fuente-pequeno);
      color: var(--color-texto-2);
    }
    form {
      display: grid;
      gap: var(--espacio-3);
    }
    mat-form-field {
      width: 100%;
    }
    .acciones {
      display: flex;
      flex-wrap: wrap;
      gap: var(--espacio-2);
      justify-content: flex-end;
    }
    .texto-nota {
      white-space: pre-wrap;
      overflow-wrap: anywhere;
    }
  `,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NotaEquipo {
  readonly negocio = inject(NegocioActual);
  private readonly clientes = inject(ClientesApi);
  private readonly reservas = inject(ReservasApi);
  private readonly destroyRef = inject(DestroyRef);
  private peticion?: Subscription;
  readonly datos = input.required<NotaEquipoDto>();
  readonly id = input.required<number>();
  readonly origen = input<'ficha' | 'reserva'>('ficha');
  readonly guardada = output<ClienteDto>();
  readonly guardando = signal(false);
  readonly guardado = signal(false);
  readonly error = signal('');
  readonly formulario = new FormGroup({
    texto: new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] }),
  });
  constructor() {
    effect(() => {
      this.id();
      this.origen();
      this.peticion?.unsubscribe();
      this.error.set('');
      this.guardado.set(false);
    });
    effect(() => {
      this.id();
      this.origen();
      this.formulario.reset({ texto: this.datos().notaEquipo ?? '' });
    });
  }
  cancelar() {
    this.formulario.reset({ texto: this.datos().notaEquipo ?? '' });
    this.error.set('');
    this.guardado.set(false);
  }
  guardar() {
    if (
      this.guardando() ||
      this.formulario.invalid ||
      !this.datos().puedeAnotar ||
      this.negocio.soloLectura()
    )
      return;
    this.guardando.set(true);
    this.guardado.set(false);
    this.error.set('');
    const texto = this.formulario.controls.texto.value;
    const peticion =
      this.origen() === 'ficha'
        ? this.clientes.anotar(this.id(), texto)
        : this.reservas.anotarCliente(this.id(), texto);
    this.peticion = peticion
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.guardando.set(false)),
      )
      .subscribe({
        next: (ficha) => {
          this.guardada.emit(ficha);
          this.guardado.set(true);
        },
        error: (error) => this.error.set(mostrarErrores(this.formulario, error)),
      });
  }
}
