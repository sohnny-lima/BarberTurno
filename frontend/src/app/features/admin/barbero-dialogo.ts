import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import {
  MAT_DIALOG_DATA,
  MatDialog,
  MatDialogModule,
  MatDialogRef,
} from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { finalize, forkJoin, take } from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { EquipoApi } from '../../core/api/equipo-api';
import { BarberoDto, CrearBarberoDto } from '../../core/modelos/catalogo';
import { EquipoDto } from '../../core/modelos/gestion';
import { NOMBRES_PAPEL } from '../../core/modelos/negocios';
import { EstadoContenido } from '../../shared/estado-contenido';
import { errorCampo, mostrarErrores } from '../../shared/formulario';
import { BarberoFoto } from './barbero-foto';
import { PasswordTemporalDialogo } from './password-temporal-dialogo';
import {
  generarPasswordTemporal,
  nombreSinEspacios,
  passwordPersonal,
} from './validadores-catalogo';

@Component({
  selector: 'app-barbero-dialogo',
  imports: [
    BarberoFoto,
    EstadoContenido,
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  providers: [EquipoApi],
  templateUrl: './barbero-dialogo.html',
  styleUrl: './catalogo-dialogo.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BarberoDialogo {
  readonly barbero = inject<BarberoDto | null>(MAT_DIALOG_DATA);
  readonly referencia = inject(MatDialogRef<BarberoDialogo, boolean>);
  private readonly api = inject(BarberosApi);
  private readonly equipo = inject(EquipoApi);
  private readonly dialogos = inject(MatDialog);
  private readonly destroyRef = inject(DestroyRef);
  /** Perfil con la foto vigente; la foto se guarda al momento, sin esperar a «Guardar». */
  readonly perfil = signal(this.barbero);
  readonly fotoCambiada = signal(false);
  readonly fotoOcupada = signal(false);
  readonly guardando = signal(false);
  readonly mensaje = signal('');
  readonly errorCampo = errorCampo;
  readonly papeles = NOMBRES_PAPEL;
  /** Personas activas del equipo sin perfil de barbero; `null` hasta la primera carga. */
  private readonly personas = signal<EquipoDto[] | null>(null);
  readonly candidatos = computed(() => this.personas() ?? []);
  readonly cargandoEquipo = signal(false);
  readonly errorEquipo = signal('');
  readonly formulario = new FormGroup({
    modo: new FormControl<'nueva' | 'vincular'>('nueva', { nonNullable: true }),
    nombre: new FormControl(this.barbero?.nombre ?? '', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.minLength(2),
        Validators.maxLength(100),
        nombreSinEspacios,
      ],
    }),
    correo: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, Validators.email, Validators.maxLength(254)],
    }),
    telefono: new FormControl(this.barbero?.telefono ?? '', {
      nonNullable: true,
      validators: [Validators.pattern('[0-9]{9}')],
    }),
    especialidad: new FormControl(this.barbero?.especialidad ?? '', {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100)],
    }),
    passwordTemporal: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required, passwordPersonal],
    }),
    usuarioId: new FormControl<number | null>(null, { validators: [Validators.required] }),
  });
  private readonly modo = toSignal(this.formulario.controls.modo.valueChanges, {
    initialValue: this.formulario.controls.modo.value,
  });
  private readonly usuarioId = toSignal(this.formulario.controls.usuarioId.valueChanges, {
    initialValue: null,
  });
  readonly elegido = computed(() =>
    this.candidatos().find((persona) => persona.usuarioId === this.usuarioId()),
  );
  /** Sin lista que elegir (cargando, con error o vacía) no hay nada que guardar. */
  readonly sinCandidatos = computed(
    () =>
      !this.barbero &&
      this.modo() === 'vincular' &&
      (this.cargandoEquipo() || !this.candidatos().length),
  );
  constructor() {
    this.ajustarModo();
  }
  /** Mientras la foto se guarda no se cierra ni se guarda el perfil: la lista quedaría desfasada. */
  ocuparFoto(ocupada: boolean) {
    this.fotoOcupada.set(ocupada);
    this.referencia.disableClose = ocupada;
  }
  ajustarModo() {
    const vincular = !this.barbero && this.formulario.controls.modo.value === 'vincular';
    const controles = this.formulario.controls;
    for (const control of [controles.nombre, controles.telefono]) {
      if (vincular) control.disable();
      else control.enable();
    }
    for (const control of [controles.correo, controles.passwordTemporal]) {
      if (vincular || this.barbero) control.disable();
      else control.enable();
    }
    controles.usuarioId.reset(null);
    if (vincular) {
      controles.usuarioId.enable();
      this.cargarCandidatos();
    } else controles.usuarioId.disable();
    controles.passwordTemporal.reset('');
    this.mensaje.set('');
  }
  /**
   * Propone a quienes pueden recibir un perfil: personal activo cuyo correo no figura en ningún
   * barbero, activo o no. Es solo ayuda para elegir; el servidor vuelve a comprobarlo al guardar.
   */
  cargarCandidatos() {
    if (this.cargandoEquipo()) return;
    this.cargandoEquipo.set(true);
    this.errorEquipo.set('');
    forkJoin({ equipo: this.equipo.listar(), barberos: this.api.listar(true) })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.cargandoEquipo.set(false)),
      )
      .subscribe({
        next: ({ equipo, barberos }) => {
          const conPerfil = new Set(barberos.map((barbero) => barbero.correo));
          this.personas.set(
            equipo.filter((p) => p.estado === 'ACTIVA' && !conPerfil.has(p.correo)),
          );
          if (!this.elegido()) this.formulario.controls.usuarioId.reset(null);
        },
        error: (error) => {
          this.personas.set(null);
          this.errorEquipo.set(mostrarErrores(new FormGroup({}), error));
        },
      });
  }
  generar() {
    this.formulario.controls.passwordTemporal.setValue(generarPasswordTemporal());
  }
  guardar() {
    if (this.guardando() || this.fotoOcupada() || this.sinCandidatos()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    const datos = this.formulario.getRawValue();
    const nueva = !this.barbero && datos.modo === 'nueva';
    const alta: CrearBarberoDto =
      datos.modo === 'vincular'
        ? { usuarioId: datos.usuarioId!, especialidad: datos.especialidad }
        : {
            nombre: datos.nombre,
            correo: datos.correo,
            telefono: datos.telefono || null,
            especialidad: datos.especialidad,
            passwordTemporal: datos.passwordTemporal,
          };
    const peticion = this.barbero
      ? this.api.editar(this.barbero.id, {
          nombre: datos.nombre,
          telefono: datos.telefono || null,
          especialidad: datos.especialidad,
        })
      : this.api.crear(alta);
    this.formulario.controls.modo.disable();
    this.guardando.set(true);
    this.referencia.disableClose = true;
    this.mensaje.set('');
    peticion
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.guardando.set(false);
          this.formulario.controls.modo.enable();
          this.referencia.disableClose = false;
        }),
      )
      .subscribe({
        next: () => {
          this.formulario.controls.passwordTemporal.reset('');
          if (nueva) {
            this.referencia
              .afterClosed()
              .pipe(take(1))
              .subscribe(() =>
                this.dialogos.open(PasswordTemporalDialogo, {
                  data: datos.passwordTemporal,
                  disableClose: true,
                  width: '480px',
                  maxWidth: 'calc(100vw - 32px)',
                  maxHeight: 'calc(100dvh - 32px)',
                  autoFocus: 'first-tabbable',
                }),
              );
          }
          this.referencia.close(true);
        },
        error: (error) => {
          this.mensaje.set(mostrarErrores(this.formulario, error));
          // Otra persona pudo vincularla o retirarla entretanto: se vuelve a elegir sobre la lista vigente.
          if (datos.modo === 'vincular' && [404, 409].includes(error.status)) {
            this.formulario.controls.usuarioId.reset(null);
            this.cargarCandidatos();
          }
        },
      });
  }
}
