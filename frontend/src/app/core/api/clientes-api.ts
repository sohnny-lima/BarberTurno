import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import {
  ClienteDto,
  ClienteResumenDto,
  ConsultaClientes,
  EditarClienteDto,
} from '../modelos/clientes';
import { Pagina } from '../modelos/pagina';
import { NegocioActual } from '../negocio/negocio-actual';

@Injectable({ providedIn: 'root' })
export class ClientesApi {
  private readonly http = inject(HttpClient);
  private readonly negocio = inject(NegocioActual).cliente();

  alta() {
    return this.http.post<unknown>(this.negocio.url('/clientes/alta'), null, {
      context: this.negocio.contexto(),
    });
  }

  listar(consulta: ConsultaClientes) {
    let params = new HttpParams();
    for (const [clave, valor] of Object.entries(consulta)) {
      if (valor !== undefined && valor !== '') params = params.set(clave, String(valor));
    }
    return this.http.get<Pagina<ClienteResumenDto>>(this.negocio.url('/clientes'), {
      params,
      context: this.negocio.contexto(),
    });
  }

  obtener(id: number) {
    return this.http.get<ClienteDto>(this.negocio.url('/clientes/') + id, {
      context: this.negocio.contexto(),
    });
  }

  editar(id: number, datos: EditarClienteDto) {
    return this.http.patch<ClienteDto>(this.negocio.url('/clientes/') + id, datos, {
      context: this.negocio.contexto(),
    });
  }

  anotar(id: number, texto: string) {
    return this.http.put<ClienteDto>(
      this.negocio.url('/clientes/') + id + '/nota',
      { texto },
      {
        context: this.negocio.contexto(),
      },
    );
  }
}
