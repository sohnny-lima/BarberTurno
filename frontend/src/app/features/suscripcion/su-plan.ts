import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { catchError, finalize, map, throwError } from 'rxjs';
import { SuscripcionApi } from '../../core/api/suscripcion-api';
import { EstadoSuscripcion, SuscripcionDto } from '../../core/modelos/suscripcion';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { ConfirmarEstadoDialogo } from '../../shared/confirmar-estado-dialogo';
import { EstadoContenido } from '../../shared/estado-contenido';
import { mostrarErrores } from '../../shared/formulario';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';

@Component({
  selector: 'app-su-plan',
  imports: [MatButtonModule, CabeceraPagina, EstadoContenido, FechaLimaPipe],
  templateUrl: './su-plan.html',
  styleUrl: './su-plan.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SuPlan {
  private readonly api = inject(SuscripcionApi);
  private readonly dialogos = inject(MatDialog);
  private readonly destroyRef = inject(DestroyRef);
  readonly negocio = inject(NegocioActual);
  readonly suscripcion = signal<SuscripcionDto | null>(null);
  readonly cargando = signal(false);
  readonly operando = signal(false);
  readonly mensaje = signal('');
  readonly propietario = () => this.negocio.usuario()?.rolNegocio === 'PROPIETARIO';
  constructor() {
    this.cargar();
  }

  cargar() {
    this.cargando.set(true);
    this.mensaje.set('');
    this.api
      .consultar()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (suscripcion) => this.suscripcion.set(suscripcion),
        error: (error) => this.mensaje.set(this.mensajeError(error)),
      });
  }

  tituloEstado(estado: EstadoSuscripcion) {
    return {
      PILOTO: 'Piloto sin vencimiento',
      EN_PRUEBA: 'Prueba gratis',
      ACTIVA: 'Activa',
      EN_GRACIA: 'Pago pendiente',
      VENCIDA: 'Vencida: el panel está en solo lectura',
    }[estado];
  }

  nombreFuncion(funcion: string) {
    return (
      {
        RESERVAS_WEB: 'Reservas por la web',
        AGENDA: 'Agenda',
        CLIENTES: 'Clientes',
        REPORTES: 'Reportes',
        EXPORTAR_EXCEL: 'Exportación a Excel',
        EQUIPO: 'Equipo e invitaciones',
        WHATSAPP: 'WhatsApp (se activa por separado)',
      }[funcion] ?? funcion
    );
  }

  cancelar() {
    const suscripcion = this.suscripcion();
    if (!suscripcion || !this.propietario() || this.operando() || suscripcion.cancelada) return;
    this.dialogos
      .open(ConfirmarEstadoDialogo, {
        width: '480px',
        maxWidth: 'calc(100vw - 32px)',
        maxHeight: 'calc(100dvh - 32px)',
        data: {
          nombre: 'la renovación',
          titulo: 'No renovar el plan',
          texto:
            'El servicio continuará hasta el fin del periodo vigente. Después, el plan vencerá y el panel quedará en solo lectura.',
          boton: 'No renovar',
          activar: true,
          riesgo: true,
          cambiar: () =>
            this.api.cancelar().pipe(
              map(() => 0),
              catchError((error: HttpErrorResponse) => {
                if (error.status !== 403 && error.status !== 409) return throwError(() => error);
                const detail =
                  error.error?.detail ??
                  (error.status === 403
                    ? 'Solo el propietario puede cancelar la renovación.'
                    : 'No se pudo cancelar la renovación. Actualice el plan e intente nuevamente.');
                return throwError(
                  () =>
                    new HttpErrorResponse({
                      status: error.status,
                      statusText: error.statusText,
                      url: error.url ?? undefined,
                      error: { ...error.error, detail },
                    }),
                );
              }),
            ),
        },
      })
      .afterClosed()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((confirmado) => {
        if (!confirmado) return;
        this.operando.set(true);
        this.api
          .consultar()
          .pipe(
            takeUntilDestroyed(this.destroyRef),
            finalize(() => this.operando.set(false)),
          )
          .subscribe({
            next: (actualizada) => this.suscripcion.set(actualizada),
            error: (error) => this.mensaje.set(this.mensajeError(error)),
          });
      });
  }

  private mensajeError(error: HttpErrorResponse) {
    if (error.status === 403)
      return 'Su rol no puede consultar esta suscripción; solo el propietario puede cancelarla.';
    if (error.status === 409)
      return error.error?.detail ?? 'No se pudo actualizar la suscripción. Intente nuevamente.';
    return mostrarErrores(new FormGroup({}), error);
  }
}
