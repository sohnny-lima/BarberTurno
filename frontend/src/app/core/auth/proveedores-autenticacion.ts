import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of, shareReplay } from 'rxjs';
import { GoogleApi } from '../api/google-api';
import { ProveedoresAutenticacionDto } from '../modelos/identidad';

/** Sin respuesta del servidor no se ofrece ninguna opción externa (ni Google ni la recuperación por correo). */
const NINGUNO: ProveedoresAutenticacionDto = { google: false, recuperacionCorreo: false };

/**
 * Consulta única y compartida de `/api/auth/proveedores`: el acceso, el botón de Google y la recuperación muestran
 * solo las opciones que el servidor tiene configuradas de verdad.
 */
@Injectable({ providedIn: 'root' })
export class ProveedoresAutenticacion {
  private readonly api = inject(GoogleApi);
  private consulta?: Observable<ProveedoresAutenticacionDto>;

  /** Devuelve los proveedores habilitados; un error no se guarda, así que la siguiente consulta reintenta. */
  consultar(): Observable<ProveedoresAutenticacionDto> {
    this.consulta ??= this.api.proveedores().pipe(
      catchError(() => {
        this.consulta = undefined;
        return of(NINGUNO);
      }),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.consulta;
  }
}
