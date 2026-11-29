import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { InvitacionEmitidaDto } from '../modelos/gestion';
import { CrearNegocioDto, NegocioCreadoDto, NegocioPlataformaDto } from '../modelos/plataforma';
import { RegistrarPagoDto, SuscripcionDto } from '../modelos/suscripcion';
import { SuscripcionApi } from './suscripcion-api';

@Injectable({ providedIn: 'root' })
export class PlataformaApi {
  private readonly http = inject(HttpClient);
  private readonly suscripcionApi = inject(SuscripcionApi);
  private readonly url = '/api/plataforma/negocios';
  listar() {
    return this.http.get<NegocioPlataformaDto[]>(this.url);
  }
  crear(datos: CrearNegocioDto) {
    return this.http.post<NegocioCreadoDto>(this.url, datos);
  }
  cambiarEstado(id: number, estado: NegocioPlataformaDto['estado']) {
    return this.http.patch<void>(this.url + '/' + id + '/estado', { estado });
  }
  reenviar(id: number) {
    return this.http.post<InvitacionEmitidaDto>(
      this.url + '/' + id + '/invitacion-propietario',
      null,
    );
  }
  revocar(id: number) {
    return this.http.delete<void>(this.url + '/' + id + '/invitacion-propietario');
  }
  consultarSuscripcion(id: number) {
    return this.suscripcionApi.consultarPlataforma(id);
  }
  iniciarPrueba(id: number) {
    return this.suscripcionApi.iniciarPrueba(id);
  }
  cambiarPlan(id: number, plan: SuscripcionDto['plan']) {
    return this.suscripcionApi.cambiarPlan(id, plan);
  }
  registrarPago(id: number, datos: RegistrarPagoDto) {
    return this.suscripcionApi.registrarPago(id, datos);
  }
}
