import { EstadoSuscripcion, PlanSuscripcion } from './suscripcion';

export interface NegocioPlataformaDto {
  id: number;
  slug: string;
  nombre: string;
  estado: 'ACTIVO' | 'SUSPENDIDO';
  miembrosActivos: number;
  plan: PlanSuscripcion;
  estadoSuscripcion: EstadoSuscripcion;
  vence?: string | null;
}
export interface CrearNegocioDto {
  nombre: string;
  slug: string;
  correoPropietario: string;
}
export interface NegocioCreadoDto extends Omit<
  NegocioPlataformaDto,
  'plan' | 'estadoSuscripcion' | 'vence'
> {
  enlaceInvitacion: string;
}
