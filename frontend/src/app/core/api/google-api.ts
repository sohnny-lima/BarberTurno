import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  PendienteGoogleDto,
  ProveedoresAutenticacionDto,
  RegistroGoogleDto,
  UsuarioSesionDto,
  VinculacionGoogleDto,
} from '../modelos/identidad';

@Injectable({ providedIn: 'root' })
export class GoogleApi {
  private readonly http = inject(HttpClient);

  proveedores() {
    return this.http.get<ProveedoresAutenticacionDto>('/api/auth/proveedores');
  }

  crearVinculacion() {
    return this.http.post<VinculacionGoogleDto>('/api/auth/google/vinculacion', null);
  }

  pendiente() {
    return this.http.get<PendienteGoogleDto>('/api/auth/google/pendiente');
  }

  vincular(password: string) {
    return this.http.post<UsuarioSesionDto>('/api/auth/google/vincular', { password });
  }

  confirmarVinculo() {
    return this.http.post<UsuarioSesionDto | null>('/api/auth/google/vincular/confirmar', null);
  }

  registrar(slug: string, datos: RegistroGoogleDto) {
    return this.http.post<UsuarioSesionDto>(
      `/api/n/${encodeURIComponent(slug)}/registro/google`,
      datos,
    );
  }
}

export function validarReturnUrl(retorno: string | null): string | null {
  if (!retorno || !retorno.startsWith('/') || retorno.startsWith('//')) return null;
  return retorno;
}
