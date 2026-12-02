import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { finalize, forkJoin, map, of, switchMap } from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { HorariosApi } from '../../core/api/horarios-api';
import { NegocioPublicoApi } from '../../core/api/negocio-publico-api';
import { ServiciosApi } from '../../core/api/servicios-api';
import { SuscripcionApi } from '../../core/api/suscripcion-api';
import { SuscripcionDto } from '../../core/modelos/suscripcion';
import { NegocioActual } from '../../core/negocio/negocio-actual';
import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { EstadoContenido } from '../../shared/estado-contenido';
import { mostrarErrores } from '../../shared/formulario';

@Component({
  selector: 'app-primeros-pasos',
  imports: [RouterLink, MatButtonModule, CabeceraPagina, EstadoContenido],
  templateUrl: './primeros-pasos.html',
  styleUrl: './primeros-pasos.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PrimerosPasos {
  readonly negocio = inject(NegocioActual);
  private readonly serviciosApi = inject(ServiciosApi);
  private readonly barberosApi = inject(BarberosApi);
  private readonly horariosApi = inject(HorariosApi);
  private readonly negocioPublicoApi = inject(NegocioPublicoApi);
  private readonly suscripcionApi = inject(SuscripcionApi);
  private readonly destroyRef = inject(DestroyRef);
  readonly cargando = signal(true);
  readonly mensaje = signal('');
  readonly serviciosListos = signal(false);
  readonly horariosListos = signal(false);
  readonly barberosListos = signal(false);
  readonly enlaceListo = signal(false);
  readonly suscripcion = signal<SuscripcionDto | null>(null);
  readonly copiando = signal(false);
  readonly mensajeCopia = signal('');

  constructor() {
    this.cargar();
  }

  get enlacePublico() {
    const slug = this.negocio.slug();
    return slug ? globalThis.location.origin + '/n/' + slug : '';
  }

  ruta(seccion: string) {
    return this.negocio.ruta(seccion);
  }

  cargar() {
    const slug = this.negocio.slug();
    if (!slug) {
      this.cargando.set(false);
      this.mensaje.set('No se pudo identificar la barbería actual.');
      return;
    }
    this.cargando.set(true);
    this.mensaje.set('');
    this.serviciosListos.set(false);
    this.horariosListos.set(false);
    this.barberosListos.set(false);
    this.enlaceListo.set(false);
    this.suscripcion.set(null);
    forkJoin({
      servicios: this.serviciosApi.listar(),
      barberos: this.barberosApi.listar(true),
      publico: this.negocioPublicoApi.consultar(slug),
      suscripcion: this.suscripcionApi.consultar(),
    })
      .pipe(
        switchMap(({ servicios, barberos, publico, suscripcion }) => {
          const activos = barberos.filter((barbero) => barbero.activo);
          const horarios = activos.length
            ? forkJoin(activos.map((barbero) => this.horariosApi.jornadas(barbero.id))).pipe(
                map((semanas) => semanas.some((semana) => semana.length > 0)),
              )
            : of(false);
          const tieneServicios = servicios.some((servicio) => servicio.activo);
          return horarios.pipe(
            map((hayHorarios) => ({
              tieneServicios,
              tieneBarberos: activos.length > 0,
              hayHorarios,
              // V2-CIERRE: el enlace solo sirve cuando la página pública ya puede recibir reservas.
              enlaceConfirmado:
                !!publico.slug && tieneServicios && activos.length > 0 && hayHorarios,
              suscripcion,
            })),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargando.set(false)),
      )
      .subscribe({
        next: (datos) => {
          this.serviciosListos.set(datos.tieneServicios);
          this.barberosListos.set(datos.tieneBarberos);
          this.horariosListos.set(datos.hayHorarios);
          this.enlaceListo.set(datos.enlaceConfirmado);
          this.suscripcion.set(datos.suscripcion);
        },
        error: (error) => this.mensaje.set(mostrarErrores(new FormGroup({}), error)),
      });
  }

  async copiarEnlace() {
    if (this.copiando() || !this.enlaceListo() || !this.enlacePublico) return;
    this.copiando.set(true);
    this.mensajeCopia.set('');
    try {
      await globalThis.navigator.clipboard.writeText(this.enlacePublico);
      this.mensajeCopia.set('Enlace copiado.');
    } catch {
      this.mensajeCopia.set('No se pudo copiar. Seleccione y copie el enlace manualmente.');
    } finally {
      this.copiando.set(false);
    }
  }
}
