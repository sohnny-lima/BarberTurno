/**
 * Configuración centralizada de la marca comercial de la plataforma (V2-DA-150, V2-DA-151).
 *
 * Marca definitiva «BarberIA», elegida por el responsable el 30/11/2026 (D-SAAS-1). La búsqueda en INDECOPI
 * y el registro de la marca siguen siendo trámites del responsable.
 */
export const MARCA = {
  nombre: 'BarberIA',
  nombreCorto: 'BarberIA',
  provisional: false,
  eslogan: 'Tu barbería, en orden.',
  descripcion: 'Plataforma de reservas y gestión para barberías',
  titular: 'Más citas. Menos desorden.',
  texto: 'Organice su agenda, administre su equipo y permita que sus clientes reserven en línea.',
  correoContacto: null as string | null,
  whatsappContacto: null as string | null,
} as const;

export type ConfiguracionMarca = typeof MARCA;
