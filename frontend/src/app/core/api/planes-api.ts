import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  CatalogoPlanesDto,
  RegistroNegocioDto,
  RegistroNegocioRespuestaDto,
} from '../modelos/planes';

/**
 * Cliente HTTP para los recursos comerciales públicos de la plataforma (`GET /api/planes` y
 * `POST /api/registro-negocio`, `docs/v2/29-saas-comercial.md` §6.2).
 */
@Injectable({ providedIn: 'root' })
export class PlanesApi {
  private readonly http = inject(HttpClient);

  /** Consulta el catálogo público de planes, los días de prueba y si el registro está abierto. */
  catalogo() {
    return this.http.get<CatalogoPlanesDto>('/api/planes');
  }

  /** Registra una cuenta de propietario junto con su barbería en modalidad de prueba gratuita. */
  registrarNegocio(datos: RegistroNegocioDto) {
    return this.http.post<RegistroNegocioRespuestaDto>('/api/registro-negocio', datos);
  }
}
