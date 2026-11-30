import { HttpClient, HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { NegocioPublicoDto } from '../modelos/negocios';
import { CONSULTA_CONTEXTO, CONSULTA_PUBLICA_NEGOCIO } from '../negocio/negocio-actual';

/** Consulta los datos públicos mínimos de una barbería para pantallas sin contexto seleccionado. */
@Injectable({ providedIn: 'root' })
export class NegocioPublicoApi {
  private readonly http = inject(HttpClient);

  /** Obtiene el nombre público de la barbería sin activar avisos globales ante un error. */
  consultar(slug: string) {
    const context = new HttpContext()
      .set(CONSULTA_PUBLICA_NEGOCIO, true)
      .set(CONSULTA_CONTEXTO, true);
    return this.http.get<NegocioPublicoDto>(`/api/n/${encodeURIComponent(slug)}/negocio`, {
      context,
    });
  }
}
