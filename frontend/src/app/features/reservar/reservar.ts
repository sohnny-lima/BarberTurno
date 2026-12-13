import { CabeceraPagina } from '../../shared/cabecera-pagina';
import { NgTemplateOutlet } from '@angular/common';
import { BreakpointObserver } from '@angular/cdk/layout';
import {
  afterRenderEffect,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { provideNativeDateAdapter } from '@angular/material/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatStepper, MatStepperModule } from '@angular/material/stepper';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { FranjaDto } from '../../core/modelos/reservas';
import { fechaCivil, fechaDatepicker, limitesDatepicker } from '../../core/tiempo/fecha-datepicker';
import { FechaLimaPipe } from '../../core/tiempo/fecha-lima-pipe';
import { fechaPresentacion } from '../../shared/fecha-presentacion';
import { Retrato } from '../../shared/retrato';
import { SelectorCliente } from '../../shared/selector-cliente';
import { TelonService } from '../../shared/telon';
import { TituloPagina } from '../../shared/titulo-pagina';
import { ReservaAsistente } from './reserva-asistente';
import { ReservaFoto } from './reserva-foto';
import { ReservaOpciones } from './reserva-opciones';
import { ReservaResumen } from './reserva-resumen';
import { ReservaEsqueleto } from './reserva-esqueleto';
import { ReservaSeleccion } from './reserva-seleccion';
import { ReservaStore } from './reserva.store';
import { sumarDias } from '../../core/tiempo/semana-lima';
import { ContactoWhatsApp } from '../../shared/contacto-whatsapp';

@Component({
  selector: 'app-reservar',
  imports: [
    CabeceraPagina,
    ContactoWhatsApp,
    NgTemplateOutlet,
    ReactiveFormsModule,
    ReservaAsistente,
    ReservaFoto,
    ReservaOpciones,
    ReservaResumen,
    ReservaEsqueleto,
    ReservaSeleccion,
    Retrato,
    SelectorCliente,
    MatButtonModule,
    MatDatepickerModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatStepperModule,
    FechaLimaPipe,
    RouterLink,
  ],
  providers: [ReservaStore, provideNativeDateAdapter()],
  templateUrl: './reservar.html',
  styleUrl: './reservar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Reservar {
  readonly store = inject(ReservaStore);
  private readonly stepper = viewChild(MatStepper);
  readonly limites = limitesDatepicker(
    new Date(),
    this.store.negocio.parametros()?.horizonteDias ?? 0,
  );
  readonly fechaControl = new FormControl<Date | null>(fechaDatepicker(this.store.fecha()));
  private readonly destroyRef = inject(DestroyRef);
  private readonly telon = inject(TelonService);
  private presentado: number | null = null;
  readonly movil = toSignal(
    inject(BreakpointObserver)
      .observe('(max-width: 767.98px)')
      .pipe(map((estado) => estado.matches)),
    { initialValue: false },
  );

  /**
   * La barbería no ofrece todavía nada reservable (sin servicios o sin profesionales activos). Solo
   * presentación: el servidor sigue validando cada reserva. No aplica a reprogramar una cita.
   */
  readonly sinOferta = computed(
    () =>
      this.store.catalogoListo() &&
      !this.store.reserva() &&
      (!this.store.servicios().length || !this.store.barberos().length),
  );
  /** Gestión de esta barbería (propietario o encargado), que puede completar la configuración. */
  readonly gestiona = computed(() =>
    ['PROPIETARIO', 'ENCARGADO'].includes(this.store.negocio.usuario()?.rolNegocio ?? ''),
  );
  readonly titulo = computed(() =>
    this.sinOferta()
      ? 'Reservas en línea no disponibles'
      : this.store.reserva()
        ? 'Reprogramar cita'
        : this.store.asistida()
          ? 'Reserva asistida'
          : this.store.paso() === 2
            ? 'Revise su turno'
            : 'Reservar un turno',
  );
  readonly subtitulo = computed(() =>
    this.sinOferta()
      ? 'Esta barbería todavía no tiene servicios o profesionales disponibles para reservar.'
      : this.store.asistida()
        ? 'Reserve en nombre de un cliente registrado.'
        : this.store.paso() === 2
          ? 'Compruebe los datos antes de confirmar.'
          : this.store.paso() === 1
            ? 'Elija el día y la hora.'
            : 'Elija servicio, día y hora. Pago presencial en la barbería.',
  );
  private readonly formatoHoraFranja = new Intl.DateTimeFormat('es-PE', {
    timeZone: 'America/Lima',
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  });
  readonly fechaCompleta = (fecha: string) =>
    new Intl.DateTimeFormat('es-PE', {
      timeZone: 'America/Lima',
      weekday: 'long',
      day: 'numeric',
      month: 'long',
      year: 'numeric',
    }).format(new Date(fecha + 'T12:00:00-05:00'));
  readonly dias = Array.from({ length: 7 }, (_, i) =>
    sumarDias(fechaCivil(this.limites.min), i),
  ).filter((dia) => dia <= fechaCivil(this.limites.max));
  readonly gruposHoras = computed(() => {
    const hora = new Intl.DateTimeFormat('es-PE', {
      timeZone: 'America/Lima',
      hour: '2-digit',
      hourCycle: 'h23',
    });
    return [
      {
        nombre: 'Mañana',
        franjas: this.store.franjas().filter((f) => Number(hora.format(new Date(f.inicio))) < 12),
      },
      {
        nombre: 'Tarde',
        franjas: this.store.franjas().filter((f) => Number(hora.format(new Date(f.inicio))) >= 12),
      },
    ];
  });
  readonly fechaLegible = fechaPresentacion;
  readonly etiquetaFranja = (franja: FranjaDto) => {
    const profesionales = franja.barberoIds.map((id) => this.nombreBarbero(id)).join(', ');
    return (
      this.formatoHoraFranja.format(new Date(franja.inicio)) +
      '–' +
      this.formatoHoraFranja.format(new Date(franja.fin)) +
      (profesionales ? ', profesionales disponibles: ' + profesionales : '')
    );
  };
  readonly diaSeleccionado = (inicio: string) =>
    new Intl.DateTimeFormat('es-PE', {
      timeZone: 'America/Lima',
      weekday: 'long',
      day: 'numeric',
    }).format(new Date(inicio));
  elegirDia(fecha: string, evento: Event) {
    this.store.elegirFecha(fecha);
    (evento.currentTarget as HTMLElement).scrollIntoView?.({ block: 'nearest', inline: 'nearest' });
  }
  constructor() {
    const tituloPagina = inject(TituloPagina);
    effect(() => tituloPagina.texto.set(this.titulo()));
    this.destroyRef.onDestroy(() => tituloPagina.texto.set(null));
    const snackbar = inject(MatSnackBar);
    const elemento = inject<ElementRef<HTMLElement>>(ElementRef);
    // La primera presentación conserva el foco; una selección restaurada cambia este índice.
    let pasoEnfocado = 0;
    let fotograma: number | undefined;
    this.destroyRef.onDestroy(() => {
      if (fotograma !== undefined) cancelAnimationFrame(fotograma);
    });
    // Material comprueba el paso anterior: sincroniza después de actualizar completed.
    afterRenderEffect(() => {
      const stepper = this.stepper();
      const paso = Math.max(0, this.store.paso() + (this.store.asistida() ? 1 : 0));
      if (!stepper) return;
      if (stepper.selectedIndex !== paso) stepper.selectedIndex = paso;
      if (pasoEnfocado === paso) return;
      pasoEnfocado = paso;
      if (fotograma !== undefined) cancelAnimationFrame(fotograma);
      // Espera el marcado del nuevo paso, también al restaurar o elegir una hora desde el store.
      fotograma = requestAnimationFrame(() => {
        elemento.nativeElement.querySelector<HTMLElement>('[data-paso="' + paso + '"]')?.focus();
      });
    });
    inject(ActivatedRoute)
      .queryParamMap.pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((params) => {
        const texto = params.get('reprogramar');
        const id = texto === null ? undefined : Number(texto);
        if (id !== undefined && (!Number.isSafeInteger(id) || id <= 0)) {
          this.store.mensaje.set('La referencia de la reserva no es válida.');
          return;
        }
        this.store.inicializar(id);
      });
    effect(() => {
      this.fechaControl.setValue(fechaDatepicker(this.store.fecha()), { emitEvent: false });
      if (this.store.enviando()) this.fechaControl.disable({ emitEvent: false });
      else this.fechaControl.enable({ emitEvent: false });
    });
    effect(() => {
      if (this.store.resultado())
        snackbar.open(
          this.store.reserva() ? 'Reserva reprogramada.' : 'Reserva creada.',
          'Cerrar',
          { duration: 6000 },
        );
    });
  }
  /** Solo en la reserva del cliente y una vez por profesional: volver atrás y seguir no lo repite. */
  private presentarProfesional() {
    const id = this.store.preferencia();
    if (
      this.store.paso() !== 1 ||
      id === this.presentado ||
      this.store.reserva() ||
      ['ADMIN', 'BARBERO'].includes(this.store.negocio.rol() ?? '')
    )
      return;
    this.presentado = id;
    const nombre = this.store.barberos().find((b) => b.id === id)?.nombre;
    if (nombre) this.telon.mostrar(`¡Vamos con ${nombre.trim().split(/\s+/)[0]}!`);
  }
  nombreBarbero(id: number) {
    return (
      this.store.barberos().find((b) => b.id === id)?.nombre ??
      this.store.reserva()?.barbero.nombre ??
      'Profesional'
    );
  }
  cambiarFecha() {
    const fecha = this.fechaControl.value;
    if (fecha && this.fechaControl.valid && !Number.isNaN(fecha.getTime()))
      this.store.elegirFecha(fechaCivil(fecha));
  }
  reintentar() {
    this.store.mensaje.set('');
    this.store.cargarFranjas();
  }
  avanzar() {
    this.store.irPaso(1);
    this.presentarProfesional();
    if (!this.store.franjas().length && !this.store.consultando()) this.store.cargarFranjas();
  }
}
