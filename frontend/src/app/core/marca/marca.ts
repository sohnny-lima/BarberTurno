/**
 * Configuración centralizada de la marca comercial de la plataforma (V2-DA-150, V2-DA-151).
 *
 * Mientras el responsable define la denominación definitiva y completa la búsqueda en INDECOPI
 * (D-SAAS-1), se publica «Turnofino» identificada explícitamente como nombre provisional.
 */
export const MARCA = {
  nombre: 'Turnofino',
  nombreCorto: 'Turnofino',
  provisional: true,
  eslogan: 'Reservas y turnos para barberías',
  descripcion: 'Plataforma web de reservas, agenda y gestión de turnos para barberías.',
  correoContacto: null as string | null,
  whatsappContacto: null as string | null,
} as const;

export type ConfiguracionMarca = typeof MARCA;
