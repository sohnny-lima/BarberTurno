import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { finalize, switchMap, tap } from 'rxjs';
import { PlataformaApi } from '../../core/api/plataforma-api';
import {
  MedioPagoSuscripcion,
  PagoSuscripcionDto,
  PlanSuscripcion,
  RegistrarPagoDto,
  SuscripcionPlataformaDto,
} from '../../core/modelos/suscripcion';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { EstadoContenido } from '../../shared/estado-contenido';
import { errorCampo, mostrarErrores } from '../../shared/formulario';

export interface SuscripcionNegocioDatos {
  id: number;
  nombre: string;
  estadoSuscripcion: SuscripcionPlataformaDto['estado'];
}

@Component({
  selector: 'app-suscripcion-negocio',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    FechaLimaPipe,
    EstadoContenido,
  ],
  templateUrl: './suscripcion-negocio.html',
  styleUrl: './suscripcion-negocio.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SuscripcionNegocio {
  readonly datos = inject<SuscripcionNegocioDatos>(MAT_DIALOG_DATA);
  readonly referencia = inject(MatDialogRef<SuscripcionNegocio, boolean>);
  private readonly api = inject(PlataformaApi);
  private readonly destroyRef = inject(DestroyRef);
  readonly suscripcion = signal<SuscripcionPlataformaDto | null>(null);
  readonly cargando = signal(false);
  readonly guardando = signal(false);
  readonly confirmarPrueba = signal(false);
  readonly modificado = signal(false);
  readonly detallePagoPendiente = signal(false);
  readonly mensaje = signal('');
  readonly pagoRegistrado = signal<PagoSuscripcionDto | null>(null);
  readonly errorCampo = errorCampo;
  readonly planes: { codigo: PlanSuscripcion; nombre: string }[] = [
    { codigo: 'PLUS', nombre: 'Plus' },
    { codigo: 'PRO', nombre: 'Pro' },
  ];
  readonly medios: { codigo: MedioPagoSuscripcion; nombre: string }[] = [
    { codigo: 'YAPE', nombre: 'Yape' },
    { codigo: 'PLIN', nombre: 'Plin' },
    { codigo: 'TRANSFERENCIA', nombre: 'Transferencia' },
    { codigo: 'EFECTIVO', nombre: 'Efectivo' },
    { codigo: 'OTRO', nombre: 'Otro' },
  ];
  readonly formularioPlan = new FormGroup({
    plan: new FormControl<PlanSuscripcion>('PLUS', {
      nonNullable: true,
      validators: Validators.required,
    }),
  });
  readonly formularioPago = new FormGroup({
    plan: new FormControl<PlanSuscripcion>('PLUS', {
      nonNullable: true,
      validators: Validators.required,
    }),
    meses: new FormControl(1, {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.min(1),
        Validators.max(12),
        Validators.pattern('^[0-9]+$'),
      ],
    }),
    medio: new FormControl<MedioPagoSuscripcion>('YAPE', {
      nonNullable: true,
      validators: Validators.required,
    }),
    referencia: new FormControl('', { nonNullable: true, validators: Validators.maxLength(80) }),
  });

  constructor() {
    this.cargar();
  }

  cargar() {
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .consultarSuscripcion(this.datos.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (suscripcion) => {
          this.suscripcion.set(suscripcion);
          this.formularioPlan.controls.plan.setValue(suscripcion.plan);
          this.formularioPago.controls.plan.setValue(suscripcion.plan);
          if (this.detallePagoPendiente()) {
            const ultimo = this.ultimoPago(suscripcion);
            if (ultimo) {
              this.pagoRegistrado.set(ultimo);
              this.detallePagoPendiente.set(false);
              this.modificado.set(true);
            } else {
              this.mensaje.set(
                'El pago se registró, pero el historial aún no muestra su detalle. No lo registre otra vez.',
              );
            }
          }
        },
        error: (error) =>
          this.mensaje.set(
            this.detallePagoPendiente()
              ? 'No se pudo consultar el importe del pago. No lo registre otra vez; reintente la actualización. ' +
                  this.mensajeError(error)
              : this.mensajeError(error),
          ),
      });
  }

  solicitarPrueba() {
    if (this.suscripcion()?.estado !== 'PILOTO' || this.guardando()) return;
    this.confirmarPrueba.set(true);
    this.mensaje.set('');
  }

  iniciarPrueba() {
    if (!this.confirmarPrueba() || this.guardando()) return;
    this.ejecutar(this.api.iniciarPrueba(this.datos.id), (suscripcion) => {
      this.suscripcion.set({ ...suscripcion, pagos: this.suscripcion()?.pagos ?? [] });
      this.confirmarPrueba.set(false);
      this.modificado.set(true);
    });
  }

  cambiarPlan() {
    if (this.guardando() || !this.suscripcion()) return;
    this.ejecutar(
      this.api.cambiarPlan(this.datos.id, this.formularioPlan.controls.plan.value),
      (suscripcion) => {
        this.suscripcion.update((anterior) =>
          anterior ? { ...anterior, ...suscripcion, pagos: anterior.pagos } : anterior,
        );
        this.modificado.set(true);
        this.referencia.close(true);
      },
    );
  }

  registrarPago() {
    this.formularioPago.markAllAsTouched();
    if (
      this.formularioPago.invalid ||
      this.guardando() ||
      this.detallePagoPendiente()
    )
      return;
    const raw = this.formularioPago.getRawValue();
    const datos: RegistrarPagoDto = {
      plan: raw.plan,
      meses: raw.meses,
      medio: raw.medio,
      ...(raw.referencia.trim() ? { referencia: raw.referencia.trim() } : {}),
    };
    this.guardando.set(true);
    this.mensaje.set('');
    this.pagoRegistrado.set(null);
    let registrado = false;
    this.api
      .registrarPago(this.datos.id, datos)
      .pipe(
        tap(() => {
          registrado = true;
        }),
        switchMap(() => this.api.consultarSuscripcion(this.datos.id)),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.guardando.set(false)),
      )
      .subscribe({
        next: (suscripcion) => {
          this.suscripcion.set(suscripcion);
          this.formularioPlan.controls.plan.setValue(suscripcion.plan);
          this.formularioPago.controls.plan.setValue(suscripcion.plan);
          const ultimo = this.ultimoPago(suscripcion);
          this.pagoRegistrado.set(ultimo);
          this.modificado.set(true);
          if (!ultimo) {
            this.detallePagoPendiente.set(true);
            this.mensaje.set(
              'El pago se registró, pero el historial aún no muestra su detalle. No lo registre otra vez.',
            );
          }
        },
        error: (error) => {
          if (registrado) {
            this.detallePagoPendiente.set(true);
            this.mensaje.set(
              'El pago se registró, pero no se pudo consultar su importe. No lo registre otra vez; actualice el detalle.',
            );
          } else this.mensaje.set(this.mensajeError(error));
        },
      });
  }

  nombreMedio(medio: MedioPagoSuscripcion) {
    return this.medios.find((opcion) => opcion.codigo === medio)?.nombre ?? medio;
  }

  nombrePlan(plan: PlanSuscripcion) {
    return plan === 'PLUS' ? 'Plus' : 'Pro';
  }

  nombreEstado(estado: SuscripcionPlataformaDto['estado']) {
    return {
      PILOTO: 'Piloto',
      EN_PRUEBA: 'En prueba',
      ACTIVA: 'Activa',
      EN_GRACIA: 'En gracia',
      VENCIDA: 'Vencida',
    }[estado];
  }

  private ultimoPago(suscripcion: SuscripcionPlataformaDto) {
    return (
      [...suscripcion.pagos].sort(
        (a, b) => Date.parse(b.registradoEn) - Date.parse(a.registradoEn),
      )[0] ?? null
    );
  }

  private ejecutar<T>(peticion: import('rxjs').Observable<T>, siguiente: (dato: T) => void) {
    this.guardando.set(true);
    this.mensaje.set('');
    peticion
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.guardando.set(false)),
      )
      .subscribe({
        next: siguiente,
        error: (error) => this.mensaje.set(this.mensajeError(error)),
      });
  }

  private mensajeError(error: HttpErrorResponse) {
    if (error.status === 403) return 'No tiene permisos para administrar suscripciones.';
    if (error.status === 409)
      return error.error?.detail ?? 'La suscripción cambió. Actualice la información e intente nuevamente.';
    return mostrarErrores(new FormGroup({}), error);
  }

  /** Importe guardado por el servidor, en la moneda del pago y con formato peruano. */
  protected importe(centimos: number, moneda: string): string {
    return new Intl.NumberFormat('es-PE', { style: 'currency', currency: moneda }).format(centimos / 100);
  }
}
