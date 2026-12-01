/** Indicaciones de presentación; los permisos de cada acción siguen viniendo del servidor. */
export type RolAyuda =
  'PROPIETARIO' | 'ENCARGADO' | 'BARBERO' | 'CLIENTE' | 'ADMIN_PLATAFORMA' | 'VISITANTE';
export interface TextoAyuda {
  puntos: readonly string[];
  enlace?: { texto: string; ruta: string; negocio?: boolean };
}
type Variantes = Partial<Record<RolAyuda, TextoAyuda>>;
const gestion = (texto: TextoAyuda): Variantes => ({ PROPIETARIO: texto, ENCARGADO: texto });
const comunes = (texto: TextoAyuda): Variantes => ({
  ...gestion(texto),
  BARBERO: texto,
  CLIENTE: texto,
  ADMIN_PLATAFORMA: texto,
});

const reprogramacion: TextoAyuda = {
  puntos: [
    'Revise el servicio y el horario de la cita actual.',
    'Elija una nueva fecha, hora o profesional disponible.',
    'Revise el resumen y guarde el cambio.',
  ],
};
const invitacion: TextoAyuda = {
  puntos: [
    'Revise la barbería y el rol de la invitación.',
    'Use Aceptar invitación cuando esté disponible para confirmar su incorporación.',
  ],
};
export const AYUDA_TEXTOS = {
  inicio: gestion({
    puntos: [
      'Revise las citas de hoy y las que esperan confirmación.',
      'Abra la agenda para atender una cita o registre una con Nueva cita.',
      'Copie el enlace de reservas para compartir su página.',
    ],
    enlace: { texto: 'Ir a la agenda', ruta: 'agenda', negocio: true },
  }),
  primerosPasos: gestion({
    puntos: [
      'Revise qué pasos están hechos y cuáles siguen pendientes.',
      'Abra cada sección para preparar servicios, barberos y horarios.',
      'Copie el enlace público para compartir su página de reservas.',
    ],
  }),
  agenda: {
    ...gestion({
      puntos: [
        'Elija un día o una semana y filtre por barbero.',
        'Seleccione una cita para ver sus datos y las acciones disponibles.',
        'Anote preferencias de servicio en Nota para el equipo cuando aparezca.',
      ],
      enlace: { texto: 'Ver clientes', ruta: 'clientes', negocio: true },
    }),
    BARBERO: {
      puntos: [
        'Consulte sus citas por día o semana.',
        'Seleccione una cita para ver sus datos y registrar la atención con las acciones disponibles.',
        'Anote preferencias del cliente en Nota para el equipo cuando aparezca.',
      ],
    },
  },
  citas: gestion({
    puntos: [
      'Busque por nombre, teléfono o código de cita.',
      'Combine fechas, barbero y estado para reducir los resultados.',
      'Abra una cita para consultar sus datos y las acciones disponibles.',
    ],
  }),
  clientes: gestion({
    puntos: [
      'Busque una ficha por nombre o teléfono.',
      'Cambie entre Solo activos y Todos para encontrar fichas inactivas.',
      'Abra Ver ficha para consultar el historial y la Nota para el equipo.',
    ],
  }),
  ficha: gestion({
    puntos: [
      'Consulte los datos de contacto y el historial de citas.',
      'Use Editar para actualizar los datos locales del cliente.',
      'Guarde preferencias de servicio en Nota para el equipo cuando aparezca.',
    ],
    enlace: { texto: 'Volver a Clientes', ruta: 'clientes', negocio: true },
  }),
  servicios: gestion({
    puntos: [
      'Cree servicios con nombre, duración y precio.',
      'Use Editar para actualizar un servicio.',
      'Active o desactive servicios y consulte los inactivos con el selector.',
    ],
  }),
  barberos: gestion({
    puntos: [
      'Agregue barberos y edite sus datos o especialidad.',
      'Revise los inactivos con Mostrar inactivos.',
      'Abra Horarios para preparar la jornada de cada profesional.',
    ],
    enlace: { texto: 'Ir a Horarios', ruta: 'admin/horarios', negocio: true },
  }),
  horarios: gestion({
    puntos: [
      'Elija el barbero cuya jornada desea configurar.',
      'Agregue los intervalos de cada día y pulse Guardar semana.',
      'Consulte, cree o retire bloqueos por fecha.',
      'Revise las citas en conflicto si un cambio no se puede guardar.',
    ],
  }),
  equipo: {
    PROPIETARIO: {
      puntos: [
        'Revise quién tiene acceso y con qué rol.',
        'Use Invitar para incorporar personal.',
        'Cambie roles o revoque accesos desde las acciones de cada persona.',
      ],
      enlace: { texto: 'Ver invitaciones', ruta: 'invitaciones', negocio: true },
    },
    ENCARGADO: {
      puntos: [
        'Revise las personas del equipo y sus roles.',
        'Use Invitar para incorporar barberos.',
        'Revoque accesos cuando aparezca la acción o salga desde su propia fila.',
      ],
      enlace: { texto: 'Ver invitaciones', ruta: 'invitaciones', negocio: true },
    },
  },
  invitaciones: {
    PROPIETARIO: {
      puntos: [
        'Complete los datos de la persona y elija su rol.',
        'Cree la invitación y comparta su enlace con esa persona.',
        'Revise las invitaciones pendientes y revoque las que ya no correspondan.',
      ],
    },
    ENCARGADO: {
      puntos: [
        'Complete los datos del barbero que desea invitar.',
        'Cree la invitación y comparta su enlace con esa persona.',
        'Revise las invitaciones pendientes y use Revocar cuando aparezca.',
      ],
    },
  },
  configuracion: {
    PROPIETARIO: {
      puntos: [
        'Actualice el nombre de su barbería y las condiciones de reserva.',
        'Agregue un WhatsApp público si desea ofrecer contacto directo desde su página y las citas.',
        'Revise los campos y pulse Guardar configuración para aplicar los cambios.',
      ],
    },
  },
  reportes: gestion({
    puntos: [
      'Elija el periodo, servicio o profesional y pulse Aplicar.',
      'Revise los totales por estado, servicio y profesional.',
      'Descargue el resumen con Descargar Excel.',
      'Consulte las citas del periodo en el historial operativo.',
    ],
  }),
  suscripcion: {
    PROPIETARIO: {
      puntos: [
        'Consulte el estado, las fechas y las funciones de su plan.',
        'Revise el límite de barberos activos de su suscripción.',
        'Use No renovar cuando esté disponible si desea detener la renovación.',
      ],
    },
    ENCARGADO: {
      puntos: [
        'Consulte el estado y las fechas del plan de la barbería.',
        'Revise las funciones incluidas y el límite de barberos activos.',
      ],
    },
  },
  whatsapp: gestion({
    puntos: [
      'Seleccione una conversación para consultar su historial.',
      'Use Ver anteriores para revisar más mensajes.',
      'Revise el aviso de disponibilidad antes de escribir una respuesta.',
    ],
  }),
  reservar: {
    ...gestion({
      puntos: [
        'Elija al cliente para registrar una cita asistida.',
        'Seleccione servicio, profesional y una hora disponible.',
        'Revise el resumen antes de confirmar.',
      ],
    }),
    CLIENTE: {
      puntos: [
        'Elija un servicio y un profesional, o Sin preferencia.',
        'Seleccione un día y una hora disponible.',
        'Revise el resumen antes de confirmar su cita.',
      ],
      enlace: { texto: 'Ver Mis citas', ruta: 'mis-citas', negocio: true },
    },
    VISITANTE: {
      puntos: [
        'Elija un servicio y un profesional, o Sin preferencia.',
        'Seleccione un día y una hora disponible.',
        'Ingrese con su cuenta cuando se le solicite para confirmar.',
      ],
    },
    BARBERO: {
      puntos: [
        'Consulte los servicios y los profesionales disponibles.',
        'Seleccione un día para consultar las horas libres.',
      ],
    },
  },
  reprogramar: { ...gestion(reprogramacion), CLIENTE: reprogramacion },
  misCitas: {
    CLIENTE: {
      puntos: [
        'Cambie entre Próximas e Historial para consultar sus citas.',
        'Filtre por fecha o estado para encontrar un turno.',
        'Use Reprogramar o Cancelar cuando la cita muestre esas acciones.',
        'Use Escribir por WhatsApp si la barbería ofrece ese contacto.',
      ],
      enlace: { texto: 'Reservar otro turno', ruta: 'reservar', negocio: true },
    },
  },
  misBarberias: comunes({
    puntos: [
      'Elija una barbería y pulse Entrar.',
      'Seleccione cómo desea entrar si tiene más de un papel en ese negocio.',
    ],
  }),
  perfil: comunes({
    puntos: [
      'Actualice su nombre y teléfono y pulse Guardar perfil.',
      'Abra Cambiar contraseña para actualizar su clave de acceso.',
    ],
    enlace: { texto: 'Cambiar contraseña', ruta: '/cambiar-password' },
  }),
  plataforma: {
    ADMIN_PLATAFORMA: {
      puntos: [
        'Cree una barbería con Nueva barbería y comparta la invitación inicial.',
        'Consulte el estado y administre la suscripción de cada negocio.',
        'Suspenda o reactive una barbería desde sus acciones.',
        'Reenvíe o revoque la invitación inicial cuando corresponda.',
      ],
    },
  },
  usuarios: gestion({
    puntos: [
      'Busque una persona por nombre y filtre por rol.',
      'Active, desactive o restablezca una contraseña con las acciones de cada persona.',
    ],
  }),
  invitacion: {
    ...comunes(invitacion),
    VISITANTE: {
      puntos: [
        'Revise la barbería y el rol de la invitación.',
        'Use Ingresar si ya tiene cuenta o Crear cuenta para completar su incorporación.',
      ],
    },
  },
  password: comunes({
    puntos: [
      'Escriba su contraseña actual y la nueva clave.',
      'Revise las indicaciones de la nueva clave y pulse Guardar contraseña.',
    ],
  }),
} satisfies Record<string, Variantes>;

export type PantallaAyuda = keyof typeof AYUDA_TEXTOS;
export function textoAyuda(pantalla: PantallaAyuda, rol: RolAyuda): TextoAyuda | null {
  return (AYUDA_TEXTOS[pantalla] as Variantes)[rol] ?? null;
}
