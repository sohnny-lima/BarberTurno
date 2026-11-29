import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { finalize } from 'rxjs';
import { ClientesApi } from '../../core/api/clientes-api';
import { ClienteDto } from '../../core/modelos/clientes';
import { errorCampo, mostrarErrores } from '../../shared/formulario';

const nombreSinSoloEspacios = Validators.pattern(/\S/);

@Component({
  selector: 'app-cliente-editar-dialogo',
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './cliente-editar-dialogo.html',
  styleUrl: './cliente-editar-dialogo.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ClienteEditarDialogo {
  readonly cliente = inject<ClienteDto>(MAT_DIALOG_DATA);
  readonly referencia = inject(MatDialogRef<ClienteEditarDialogo, ClienteDto | undefined>);
  private readonly api = inject(ClientesApi);
  private readonly destroyRef = inject(DestroyRef);
  readonly guardando = signal(false);
  readonly mensaje = signal('');
  readonly errorCampo = errorCampo;
  readonly formulario = new FormGroup({
    nombre: new FormControl(this.cliente.nombre, {
      nonNullable: true,
      validators: [Validators.required, Validators.maxLength(100), nombreSinSoloEspacios],
    }),
    telefono: new FormControl(this.cliente.telefono ?? '', {
      nonNullable: true,
      validators: [Validators.pattern(/^[0-9]{1,16}$/)],
    }),
  });

  guardar() {
    if (this.guardando()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.invalid) return;
    const valores = this.formulario.getRawValue();
    const nombre = valores.nombre.trim();
    const telefono = valores.telefono.trim() || null;
    this.guardando.set(true);
    this.referencia.disableClose = true;
    this.mensaje.set('');
    this.api
      .editar(this.cliente.id, { nombre, telefono })
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => {
          this.guardando.set(false);
          this.referencia.disableClose = false;
        }),
      )
      .subscribe({
        next: (actualizado) => this.referencia.close(actualizado),
        error: (error) => this.mensaje.set(mostrarErrores(this.formulario, error)),
      });
  }
}
