import { NegocioActual } from '../negocio/negocio-actual';
import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class ClientesApi {
  private readonly http = inject(HttpClient);
  private readonly negocio = inject(NegocioActual).cliente();

  alta() {
    return this.http.post<unknown>(this.negocio.url('/clientes/alta'), null, {
      context: this.negocio.contexto(),
    });
  }
}
