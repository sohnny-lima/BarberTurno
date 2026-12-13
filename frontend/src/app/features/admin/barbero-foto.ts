import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  input,
  model,
  output,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormGroup } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { finalize, Observable } from 'rxjs';
import { BarberosApi } from '../../core/api/barberos-api';
import { BarberoDto } from '../../core/modelos/catalogo';
import { mostrarErrores } from '../../shared/formulario';
import { recortarFoto } from '../../shared/foto-recortada';
import { Retrato } from '../../shared/retrato';

/** Sube, cambia o quita la foto de un perfil ya creado; se guarda al momento, aparte del formulario. */
@Component({
  selector: 'app-barbero-foto',
  imports: [MatButtonModule, Retrato],
  template: `<app-retrato [barbero]="barbero()" />
    <div class="cuerpo">
      <strong id="titulo-foto">Foto del profesional</strong>
      <p class="ayuda" id="ayuda-foto">
        Súbala solo con el permiso del profesional. Se verá en la página pública de reservas.
      </p>
      <div class="botones">
        <input
          #archivo
          type="file"
          accept="image/*"
          hidden
          aria-label="Archivo de la foto"
          (change)="elegir(archivo)"
        />
        <button
          mat-stroked-button
          type="button"
          aria-describedby="ayuda-foto"
          [disabled]="ocupado() || deshabilitada()"
          (click)="archivo.click()"
        >
          {{ ocupado() ? 'Guardando…' : barbero().foto ? 'Cambiar foto' : 'Subir foto' }}
        </button>
        @if (barbero().foto) {
          <button
            mat-button
            type="button"
            [disabled]="ocupado() || deshabilitada()"
            (click)="quitar()"
          >
            Quitar foto
          </button>
        }
      </div>
      <p class="estado-foto" role="status">{{ estado() }}</p>
      @if (mensaje()) {
        <p class="mensaje" role="alert">{{ mensaje() }}</p>
      }
    </div>`,
  styleUrl: './barbero-foto.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BarberoFoto {
  private readonly api = inject(BarberosApi);
  private readonly destroyRef = inject(DestroyRef);
  readonly barbero = model.required<BarberoDto>();
  /** Evita dos escrituras a la vez sobre el mismo perfil. */
  readonly deshabilitada = input(false);
  readonly cambiada = output<void>();
  /** Compartido con el diálogo, que no se cierra mientras la foto se guarda. */
  readonly ocupado = model(false);
  readonly mensaje = signal('');
  readonly estado = signal('');

  async elegir(entrada: HTMLInputElement) {
    const archivo = entrada.files?.[0];
    // Permite volver a elegir el mismo archivo tras un error.
    entrada.value = '';
    if (!archivo || this.ocupado()) return;
    this.ocupado.set(true);
    this.mensaje.set('');
    this.estado.set('');
    let foto: Blob;
    try {
      foto = await recortarFoto(archivo);
    } catch {
      this.ocupado.set(false);
      this.mensaje.set('No se pudo leer la imagen. Pruebe con una foto JPG o PNG.');
      return;
    }
    if (this.destroyRef.destroyed) return;
    this.enviar(this.api.subirFoto(this.barbero().id, foto), 'Foto guardada.');
  }
  quitar() {
    if (this.ocupado()) return;
    this.ocupado.set(true);
    this.mensaje.set('');
    this.estado.set('');
    this.enviar(this.api.quitarFoto(this.barbero().id), 'Foto retirada.');
  }
  private enviar(peticion: Observable<BarberoDto>, aviso: string) {
    peticion
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.ocupado.set(false)),
      )
      .subscribe({
        next: (barbero) => {
          this.barbero.set(barbero);
          this.estado.set(aviso);
          this.cambiada.emit();
        },
        error: (error) => this.mensaje.set(mostrarErrores(new FormGroup({}), error)),
      });
  }
}
