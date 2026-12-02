import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { PlanesApi } from '../../core/api/planes-api';
import { ConfiguracionMarca, MARCA } from '../../core/marca/marca';
import { MarcaProvisional } from '../../core/marca/marca-provisional';
import { Isotipo } from '../../core/marca/isotipo';
import { CatalogoPlanesDto, PlanCatalogoDto } from '../../core/modelos/planes';
import { marcarPresentado } from '../../core/notificaciones/errores-presentados';
import { EstadoContenido } from '../../shared/estado-contenido';

export type ColumnaPlan = 'PRUEBA' | 'PLUS' | 'PRO';

export interface FuncionDisponibleVista {
  titulo: string;
  descripcion: string;
  icono: string;
}

export interface CapturaDemostracionVista {
  src: string;
  alt: string;
  titulo: string;
  descripcion: string;
  width: number;
  height: number;
  movil?: boolean;
}

export interface FilaComparativaPlan {
  funcion: string;
  tipo: 'incluido' | 'barberos' | 'proximamente-pro';
}

export interface PreguntaFrecuenteVista {
  pregunta: string;
  respuesta: string;
}

const FORMATEADOR_SOLES = new Intl.NumberFormat('es-PE', {
  style: 'currency',
  currency: 'PEN',
});

/**
 * Web comercial de la plataforma para dueños y encargados de barberías (`/para-barberias`,
 * `docs/v2/29-saas-comercial.md` §3 y §8).
 *
 * Presenta las funciones realmente disponibles, capturas reales con datos ficticios de
 * demostración, la tabla comparativa de planes alimentada por `GET /api/planes`, preguntas
 * frecuentes sobre el ciclo de suscripción y los canales de contacto configurados en `MARCA`.
 */
@Component({
  selector: 'app-para-barberias',
  imports: [Isotipo, MatButtonModule, RouterLink, MarcaProvisional, EstadoContenido],
  templateUrl: './para-barberias.html',
  styleUrl: './para-barberias.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ParaBarberias implements OnInit {
  private readonly planesApi = inject(PlanesApi);
  private readonly destroyRef = inject(DestroyRef);

  /** Configuración de marca activa (permite inyectar variantes en pruebas unitarias). */
  readonly marca = signal<ConfiguracionMarca>(MARCA);

  /** Estado de carga del catálogo de planes. */
  readonly cargandoPlanes = signal(true);

  /** Mensaje de error si falla la consulta `GET /api/planes`. */
  readonly errorPlanes = signal('');

  /** Catálogo público devuelto por `GET /api/planes`. */
  readonly catalogo = signal<CatalogoPlanesDto | null>(null);

  /** Columna activa en la vista móvil para que la tabla comparativa no desborde en 360–390 px. */
  readonly planMovil = signal<ColumnaPlan>('PLUS');

  /** Plan Plus obtenido del catálogo del servidor. */
  readonly planPlus = computed<PlanCatalogoDto | null>(
    () => this.catalogo()?.planes.find((p) => p.codigo === 'PLUS') ?? null,
  );

  /** Plan Pro obtenido del catálogo del servidor. */
  readonly planPro = computed<PlanCatalogoDto | null>(
    () => this.catalogo()?.planes.find((p) => p.codigo === 'PRO') ?? null,
  );

  /**
   * Indica si el alta pública de nuevas barberías está abierta. Solo es cierto cuando el
   * catálogo del servidor lo confirma: mientras carga o si falla, no se ofrece el alta.
   */
  readonly registroAbierto = computed(() => this.catalogo()?.registroAbierto === true);

  /** Indica que el servidor informó el alta pública como cerrada. */
  readonly registroCerrado = computed(() => this.catalogo()?.registroAbierto === false);

  /** Días de prueba gratuita informados por el servidor. */
  readonly diasPrueba = computed(() => this.catalogo()?.diasPrueba ?? 7);

  /** Límite de barberos activos del plan Plus (y de la prueba). */
  readonly limitePlus = computed(() => this.planPlus()?.limiteBarberos ?? 5);

  /** Límite de barberos activos del plan Pro. */
  readonly limitePro = computed(() => this.planPro()?.limiteBarberos ?? 15);

  /** Funciones disponibles actualmente según la matriz honesta (§3). */
  readonly funcionesDisponibles: readonly FuncionDisponibleVista[] = [
    {
      titulo: 'Página pública de reservas',
      descripcion:
        'Su barbería cuenta con un enlace web propio (/n/su-barberia) con reserva guiada paso a paso para que sus clientes elijan servicio, profesional, día y hora.',
      icono: 'M4 5h16v16H4zM8 3v4M16 3v4M4 10h16M9 15l2 2 4-4',
    },
    {
      titulo: 'Agenda visual por día y semana',
      descripcion:
        'Organice los turnos de cada barbero en una cuadrícula horaria con línea de hora actual, bloqueos visibles y panel de detalle con acciones rápidas.',
      icono: 'M4 5h16v16H4zM8 3v4M16 3v4M4 10h16M8 14h2M14 14h2M8 18h2',
    },
    {
      titulo: 'Citas, Mis citas y avisos en la app',
      descripcion:
        'Busque citas por cliente, teléfono, código, fecha, barbero o estado. Sus clientes consultan o reprograman sus turnos y reciben avisos en la aplicación.',
      icono: 'M9 6h12M9 12h12M9 18h12M4 6h1M4 12h1M4 18h1',
    },
    {
      titulo: 'Clientes con ficha e historial',
      descripcion:
        'Consulte el padrón de clientes de su barbería, su teléfono de contacto directo, el recuento de citas completadas o inasistencias y su historial operativo.',
      icono:
        'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M13 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0M22 21v-2a4 4 0 0 0-3-3.9M16 3.1a4 4 0 0 1 0 7.8',
    },
    {
      titulo: 'Servicios, precios, horarios y bloqueos',
      descripcion:
        'Configure su catálogo de servicios con duración y precio en soles, defina la jornada semanal de cada barbero y registre descansos o ausencias.',
      icono:
        'M9 7a3 3 0 1 1-6 0 3 3 0 0 1 6 0M9 17a3 3 0 1 1-6 0 3 3 0 0 1 6 0M8 9l13 11M8 15L21 4',
    },
    {
      titulo: 'Equipo con roles e invitaciones',
      descripcion:
        'Incorpore encargados y barberos mediante enlaces de invitación. Cada integrante entra con su propia cuenta y ve únicamente lo que corresponde a su función.',
      icono:
        'M15 8a3 3 0 1 1-6 0 3 3 0 0 1 6 0M5 21v-2a7 7 0 0 1 14 0v2M18 4a3 3 0 0 1 0 6M21 20v-2a6 6 0 0 0-3-5',
    },
    {
      titulo: 'Reportes de resumen y exportación a Excel',
      descripcion:
        'Revise el resumen operativo por estado, servicio y profesional en el periodo que elija y descargue el reporte en formato Excel (.xlsx).',
      icono: 'M6 3h12v18H6zM9 7h6M9 11h6M9 15h4',
    },
    {
      titulo: 'App instalable (PWA)',
      descripcion:
        'Instale la aplicación en la pantalla de inicio del celular o computador tanto para el equipo de la barbería como para sus clientes.',
      icono: 'M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2zM12 18h.01',
    },
  ];

  /** Capturas reales servidas desde `frontend/public/comercial/` con dimensiones intrínsecas reales. */
  readonly capturasDemostracion: readonly CapturaDemostracionVista[] = [
    {
      src: '/comercial/agenda-semana.png',
      alt: 'Vista semanal de la agenda con citas distribuidas por día y franja horaria',
      titulo: 'Agenda semanal',
      descripcion: 'Panorama completo de los siete días de la semana con conteo por estado.',
      width: 1440,
      height: 1646,
    },
    {
      src: '/comercial/agenda-detalle.png',
      alt: 'Vista diaria de la agenda por barbero con el panel lateral de detalle de una cita',
      titulo: 'Agenda diaria y detalle de cita',
      descripcion:
        'Columnas por barbero, indicador de hora actual y panel con datos y acciones de la cita.',
      width: 1440,
      height: 900,
    },
    {
      src: '/comercial/citas.png',
      alt: 'Listado de citas con filtros por búsqueda, rango de fechas, barbero y estado',
      titulo: 'Búsqueda y filtro de citas',
      descripcion: 'Localice cualquier turno por nombre, teléfono, código BT o estado.',
      width: 1440,
      height: 900,
    },
    {
      src: '/comercial/cliente-ficha.png',
      alt: 'Ficha de un cliente con sus datos de contacto, indicadores de asistencia e historial',
      titulo: 'Ficha e historial del cliente',
      descripcion:
        'Contacto directo, resumen de citas completadas o inasistencias e historial del último año.',
      width: 1440,
      height: 900,
    },
    {
      src: '/comercial/reportes.png',
      alt: 'Pantalla de reportes e historial operativo con gráficos y botón para descargar Excel',
      titulo: 'Reportes y descarga en Excel',
      descripcion:
        'Totales por estado, distribución por servicio y profesional, y exportación a .xlsx.',
      width: 1440,
      height: 1523,
    },
    {
      src: '/comercial/servicios.png',
      alt: 'Catálogo de servicios de la barbería con duración en minutos y precio en soles',
      titulo: 'Catálogo de servicios',
      descripcion: 'Administración de cortes y servicios con duración, precio y estado activo.',
      width: 1440,
      height: 900,
    },
    {
      src: '/comercial/reserva-celular-servicio.png',
      alt: 'Paso de elección de servicio y profesional en la reserva pública desde el celular',
      titulo: 'Reserva desde el celular: servicio',
      descripcion: 'El cliente elige el servicio y su barbero preferido desde su teléfono.',
      width: 390,
      height: 844,
      movil: true,
    },
    {
      src: '/comercial/reserva-celular-dia-hora.png',
      alt: 'Paso de elección de día y horario disponible en la reserva pública desde el celular',
      titulo: 'Reserva desde el celular: día y hora',
      descripcion: 'Horarios disponibles calculados en tiempo real según la jornada del equipo.',
      width: 390,
      height: 844,
      movil: true,
    },
  ];

  /** Filas de la tabla comparativa de planes según la matriz honesta (§3). */
  readonly filasComparativa: readonly FilaComparativaPlan[] = [
    {
      funcion: 'Página pública de reservas propia (/n/su-barberia) y reserva guiada',
      tipo: 'incluido',
    },
    {
      funcion: 'Agenda por día y semana, Citas con filtros, Mis citas y avisos en la app',
      tipo: 'incluido',
    },
    {
      funcion: 'Clientes con ficha e historial',
      tipo: 'incluido',
    },
    {
      funcion: 'Servicios, precios, horarios y bloqueos',
      tipo: 'incluido',
    },
    {
      funcion: 'Equipo con roles e invitaciones',
      tipo: 'incluido',
    },
    {
      funcion: 'Barberos activos',
      tipo: 'barberos',
    },
    {
      funcion: 'Reporte de resumen y exportación a Excel',
      tipo: 'incluido',
    },
    {
      funcion: 'App instalable (PWA)',
      tipo: 'incluido',
    },
    {
      funcion: 'Bot de WhatsApp',
      tipo: 'proximamente-pro',
    },
    {
      funcion: 'Recordatorios por WhatsApp',
      tipo: 'proximamente-pro',
    },
    {
      funcion: 'Varias sedes',
      tipo: 'proximamente-pro',
    },
    {
      funcion: 'Caja y cobros a clientes',
      tipo: 'proximamente-pro',
    },
    {
      funcion: 'Comisiones de barberos',
      tipo: 'proximamente-pro',
    },
    {
      funcion: 'Facturación electrónica SUNAT, DNI/RUC',
      tipo: 'proximamente-pro',
    },
  ];

  /** Preguntas frecuentes sobre prueba, pagos, cancelación, uso móvil, sedes y datos (§4 y §8). */
  readonly preguntasFrecuentes: readonly PreguntaFrecuenteVista[] = [
    {
      pregunta: '¿Qué incluye la prueba gratis y qué pasa al terminar los 7 días?',
      respuesta:
        'Incluye todas las funciones disponibles del plan Plus durante 7 días sin pedir tarjeta de crédito. Al terminar la prueba no hay ningún cargo automático: su barbería pasa a modo de solo lectura (puede seguir consultando su agenda, citas, clientes y reportes) hasta que elija activar un plan.',
    },
    {
      pregunta: '¿Cómo se paga la suscripción mensual?',
      respuesta:
        'El pago es manual en soles mediante Yape, Plin o transferencia bancaria. Una vez realizado el abono, se confirma al escribirnos por nuestros canales de atención y la administración registra los meses contratados.',
    },
    {
      pregunta: '¿Puedo cancelar en cualquier momento?',
      respuesta:
        'Sí. El propietario puede anular la renovación cuando lo desee y conserva el servicio completo hasta el final del periodo vigente. No se realizan reembolsos por periodos parciales y los datos del reporte siempre se pueden exportar a Excel.',
    },
    {
      pregunta: '¿Mis clientes tienen que descargar alguna aplicación para reservar?',
      respuesta:
        'No. Sus clientes reservan directamente desde el enlace web de su barbería en cualquier navegador. Si lo desean, también pueden instalar la aplicación web en su celular.',
    },
    {
      pregunta: '¿Puedo atender y revisar la agenda desde el celular?',
      respuesta:
        'Sí. Tanto la página pública de reservas como el panel del dueño, encargados y barberos están diseñados para funcionar en celulares, tabletas y computadoras.',
    },
    {
      pregunta: '¿Puedo administrar varias sedes o sucursales desde una misma barbería?',
      respuesta:
        'Todavía no. Actualmente cada suscripción corresponde a una barbería con una sede incluida. La gestión de varias sedes está planificada como evolución futura.',
    },
    {
      pregunta: '¿Qué pasa con mis datos y los de mis clientes?',
      respuesta:
        'La información de su barbería es suya y se mantiene aislada de cualquier otro negocio. Incluso si su suscripción vence, usted conserva el acceso de solo lectura a su agenda, clientes y reportes, incluida la exportación a Excel.',
    },
  ];

  ngOnInit(): void {
    this.cargarPlanes();
  }

  /** Consulta `GET /api/planes` y actualiza la tabla comparativa o el estado de error. */
  cargarPlanes(): void {
    this.cargandoPlanes.set(true);
    this.errorPlanes.set('');
    this.planesApi
      .catalogo()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargandoPlanes.set(false)),
      )
      .subscribe({
        next: (catalogo) => {
          this.catalogo.set(catalogo);
        },
        error: (error: HttpErrorResponse) => {
          marcarPresentado(error);
          this.errorPlanes.set('No pudimos cargar los planes y precios. Intente nuevamente.');
        },
      });
  }

  /** Selecciona la columna de plan visible en pantallas móviles. */
  seleccionarPlanMovil(plan: ColumnaPlan): void {
    this.planMovil.set(plan);
  }

  /**
   * Formatea un importe en céntimos de sol peruano usando `Intl.NumberFormat('es-PE', PEN)`.
   *
   * @param precioCentimos - Precio expresado en céntimos (p. ej. `4000` para cuarenta soles).
   * @returns Importe formateado en soles peruanos.
   */
  formatearPrecio(precioCentimos: number): string {
    return FORMATEADOR_SOLES.format(precioCentimos / 100);
  }
}
