import { ReservaDto } from '../../core/modelos/reservas';
import { BloqueoDto, JornadaDto } from '../../core/modelos/horarios';
import { instanteLima } from '../../core/tiempo/instante-lima';

const HORA_LIMA = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'America/Lima',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});
const DIA_MS = 24 * 60 * 60 * 1000;

/** Tramo de un bloqueo dentro de un día civil de Lima, en minutos desde medianoche. */
export interface BloqueoDia {
  id: number;
  motivo: string;
  desde: number;
  hasta: number;
}

/** Convierte una hora civil Lima a minutos desde medianoche. */
export function minutosHora(hora: string): number {
  const [horas, minutos] = hora.split(':').map(Number);
  return horas * 60 + (minutos || 0);
}

/** Devuelve lunes = 1 y domingo = 7 para una fecha civil ISO. */
export function diaSemanaLima(fecha: string): number {
  const dia = new Date(fecha + 'T12:00:00Z').getUTCDay();
  return dia === 0 ? 7 : dia;
}

/** Calcula posición y altura visual usando 1,6 px por minuto. */
export function posicionCita(inicio: string, fin: string, desdeMinutos: number) {
  const inicioMinutos = instanteMinutos(inicio);
  const finMinutos = instanteMinutos(fin);
  return {
    top: (inicioMinutos - desdeMinutos) * 1.6,
    height: Math.max((finMinutos - inicioMinutos) * 1.6, 24),
  };
}

/** Reparte citas solapadas en carriles dentro de una columna. */
export function carrilesCitas(filas: ReservaDto[]) {
  const ordenadas = [...filas].sort(
    (a, b) => Date.parse(a.inicio) - Date.parse(b.inicio) || a.id - b.id,
  );
  const resultado = new Map<number, { lane: number; lanes: number }>();
  let grupo: ReservaDto[] = [];
  let finGrupo = -1;

  const cerrar = () => {
    if (!grupo.length) return;
    const lanes: number[] = [];
    const asignaciones = new Map<number, number>();
    for (const reserva of grupo) {
      const inicio = Date.parse(reserva.inicio);
      let lane = lanes.findIndex((fin) => fin <= inicio);
      if (lane === -1) lane = lanes.length;
      lanes[lane] = Date.parse(reserva.fin);
      asignaciones.set(reserva.id, lane);
    }
    const total = Math.max(lanes.length, 1);
    for (const reserva of grupo)
      resultado.set(reserva.id, { lane: asignaciones.get(reserva.id)!, lanes: total });
  };

  for (const reserva of ordenadas) {
    const inicio = Date.parse(reserva.inicio);
    if (grupo.length && inicio >= finGrupo) {
      cerrar();
      grupo = [];
      finGrupo = -1;
    }
    grupo.push(reserva);
    finGrupo = Math.max(finGrupo, Date.parse(reserva.fin));
  }
  cerrar();
  return resultado;
}

/** Devuelve los intervalos del día civil, o vacío si no hay jornada. */
export function jornadasDelDia(jornadas: JornadaDto[], fecha: string): JornadaDto[] {
  const dia = diaSemanaLima(fecha);
  return jornadas.filter((jornada) => jornada.diaSemana === dia);
}

/** Indica si el instante civil está dentro de una jornada. */
export function instanteEnJornada(inicio: string, jornadas: JornadaDto[], fecha: string): boolean {
  const intervalos = jornadasDelDia(jornadas, fecha);
  if (!intervalos.length) return false;
  const hora = minutoInstantLima(inicio);
  return intervalos.some((jornada) => {
    const desde = minutosHora(jornada.horaInicio);
    const hasta = minutosHora(jornada.horaFin);
    return hora >= desde && hora < hasta;
  });
}

/**
 * Bloqueos que se cruzan con el día civil de Lima, recortados a ese día: un bloqueo de varios días
 * (vacaciones, lote) aparece en cada uno de ellos.
 */
export function bloqueosDelDia(bloqueos: BloqueoDto[], fecha: string): BloqueoDia[] {
  const inicioDia = Date.parse(instanteLima(fecha, '00:00'));
  const finDia = inicioDia + DIA_MS;
  return bloqueos
    .filter((b) => Date.parse(b.inicio) < finDia && Date.parse(b.fin) > inicioDia)
    .map((b) => ({
      id: b.id,
      motivo: b.motivo,
      desde: Date.parse(b.inicio) <= inicioDia ? 0 : instanteMinutos(b.inicio),
      hasta: Date.parse(b.fin) >= finDia ? 24 * 60 : instanteMinutos(b.fin),
    }));
}

/** Minutos desde la medianoche de Lima de un instante ISO-8601 (con cualquier desfase). */
export function instanteMinutos(instante: string): number {
  return minutoInstantLima(instante);
}

function minutoInstantLima(instante: string): number {
  const fecha = new Date(instante);
  if (Number.isNaN(fecha.getTime())) return 0;
  const partes = HORA_LIMA.formatToParts(fecha);
  const valor = (tipo: string) => Number(partes.find((p) => p.type === tipo)?.value ?? 0);
  return valor('hour') * 60 + valor('minute');
}
