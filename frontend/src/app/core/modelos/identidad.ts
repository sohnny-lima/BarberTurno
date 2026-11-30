export type Rol = 'CLIENTE' | 'BARBERO' | 'ADMIN';

export interface UsuarioSesionDto {
  id: number;
  nombre: string;
  correo: string;
  rol: Rol | null;
  barberoId?: number | null;
  debeCambiarPassword: boolean;
  rolNegocio?: import('./negocios').RolPersonal | null;
  rolPlataforma?: 'ADMIN_PLATAFORMA' | null;
}
export interface LoginDto {
  correo: string;
  password: string;
}
export interface RegistroDto extends LoginDto {
  nombre: string;
  telefono: string;
  aceptaPrivacidad: boolean;
}
export interface CambiarPasswordDto {
  passwordActual: string;
  passwordNueva: string;
}
export interface PerfilDto {
  id: number;
  nombre: string;
  correo: string;
  telefono: string | null;
  rol: Rol | null;
}
export interface ActualizarPerfilDto {
  nombre: string;
  telefono: string | null;
}
export interface ErrorCampo {
  campo: string;
  mensaje: string;
}
export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  detail: string;
  instance?: string;
  codigo: string;
  errores?: ErrorCampo[];
}

export interface ProveedoresAutenticacionDto {
  google: boolean;
  /** Hay proveedor de correo: se ofrece «¿Olvidó su contraseña?» (sin él la opción no se muestra). */
  recuperacionCorreo: boolean;
}

export interface PendienteGoogleDto {
  tipo: 'REGISTRO' | 'VINCULAR_CONTRASENA' | 'VINCULAR_SESION';
  correo: string;
  nombre: string;
}

export interface VinculacionGoogleDto {
  url: string;
}

export interface RegistroGoogleDto {
  telefono: string;
  aceptaPrivacidad: boolean;
}
