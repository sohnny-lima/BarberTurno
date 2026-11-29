import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  RegistrarPagoDto,
  SuscripcionDto,
  SuscripcionPlataformaDto,
} from '../modelos/suscripcion';
import { NegocioActual } from '../negocio/negocio-actual';

@Injectable({ providedIn: 'root' })
export class SuscripcionApi {
  private readonly http = inject(HttpClient);
  private readonly negocioActual = inject(NegocioActual);

  consultar() {
    const negocio = this.negocioActual.cliente();
    return this.http.get<SuscripcionDto>(negocio.url('/suscripcion'), {
      context: negocio.contexto(),
    });
  }

  cancelar() {
    const negocio = this.negocioActual.cliente();
    return this.http.post<void>(negocio.url('/suscripcion/cancelacion'), null, {
      context: negocio.contexto(),
    });
  }

  consultarPlataforma(id: number) {
    return this.http.get<SuscripcionPlataformaDto>(this.urlPlataforma(id));
  }

  iniciarPrueba(id: number) {
    return this.http.post<SuscripcionDto>(this.urlPlataforma(id) + '/prueba', null);
  }

  cambiarPlan(id: number, plan: SuscripcionDto['plan']) {
    return this.http.patch<SuscripcionDto>(this.urlPlataforma(id), { plan });
  }

  registrarPago(id: number, datos: RegistrarPagoDto) {
    return this.http.post<SuscripcionDto>(this.urlPlataforma(id) + '/pagos', datos);
  }

  private urlPlataforma(id: number) {
    return '/api/plataforma/negocios/' + id + '/suscripcion';
  }
}
