export interface NotaEquipoDto {
  notaEquipo?: string | null;
  notaActualizadaEn?: string | null;
  puedeAnotar?: boolean;
}
export interface ClienteDto extends NotaEquipoDto {
  id: number;
  nombre: string;
  telefono: string | null;
  activo: boolean;
}

export interface EditarClienteDto {
  nombre: string;
  telefono: string | null;
}

export interface ClienteResumenDto {
  id: number;
  nombre: string;
  telefono: string | null;
  activo: boolean;
  tieneCuenta: boolean;
  citas: number;
  completadas: number;
  inasistencias: number;
  canceladas: number;
  ultimaVisita: string | null;
  proximaCita: string | null;
}

export interface ConsultaClientes {
  q?: string;
  activos?: boolean;
  pagina: number;
  tamano: number;
}
