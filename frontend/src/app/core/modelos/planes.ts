/** Código identificador de los planes comerciales publicados por el servidor (§6.2 y §6.3). */
export type CodigoPlan = 'PLUS' | 'PRO';

/** Plan comercial devuelto dentro del catálogo público `GET /api/planes`. */
export interface PlanCatalogoDto {
  codigo: CodigoPlan;
  nombre: string;
  precioCentimos: number;
  moneda: string;
  limiteBarberos: number;
  funciones: string[];
}

/** Respuesta del catálogo público de planes `GET /api/planes` (§6.2). */
export interface CatalogoPlanesDto {
  registroAbierto: boolean;
  diasPrueba: number;
  planes: PlanCatalogoDto[];
}

/** Cuerpo de solicitud para el alta pública de un dueño y su barbería `POST /api/registro-negocio` (§6.2). */
export interface RegistroNegocioDto {
  nombreNegocio: string;
  slug: string;
  nombre: string;
  correo: string;
  telefono?: string;
  password: string;
  aceptaTerminos: true;
}

/** Respuesta 201 al completar el alta de un dueño y su barbería `POST /api/registro-negocio` (§6.2). */
export interface RegistroNegocioRespuestaDto {
  slug: string;
  nombre: string;
  pruebaFin: string;
}
