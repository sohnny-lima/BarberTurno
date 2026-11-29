export type EstadoSuscripcion = 'PILOTO' | 'EN_PRUEBA' | 'ACTIVA' | 'EN_GRACIA' | 'VENCIDA';
export type PlanSuscripcion = 'PLUS' | 'PRO';
export type MedioPagoSuscripcion = 'YAPE' | 'PLIN' | 'TRANSFERENCIA' | 'EFECTIVO' | 'OTRO';

export interface SuscripcionDto {
  plan: PlanSuscripcion;
  modalidad: 'PILOTO' | 'PRUEBA' | 'PAGADA';
  estado: EstadoSuscripcion;
  operativa: boolean;
  pruebaFin?: string | null;
  periodoFin?: string | null;
  graciaFin?: string | null;
  cancelada: boolean;
  diasRestantes?: number | null;
  limiteBarberos: number;
  funciones: string[];
}

export interface PagoSuscripcionDto {
  id: number;
  plan: PlanSuscripcion;
  meses: number;
  montoCentimos: number;
  moneda: string;
  periodoInicio: string;
  periodoFin: string;
  medio: MedioPagoSuscripcion;
  referencia?: string | null;
  registradoEn: string;
}

export interface SuscripcionPlataformaDto extends SuscripcionDto {
  pagos: PagoSuscripcionDto[];
}

export interface RegistrarPagoDto {
  plan: PlanSuscripcion;
  meses: number;
  medio: MedioPagoSuscripcion;
  referencia?: string;
}
