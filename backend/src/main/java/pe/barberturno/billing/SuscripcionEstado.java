package pe.barberturno.billing;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;

/**
 * Cálculo puro del estado efectivo y del tiempo restante de una suscripción.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public final class SuscripcionEstado {
    private SuscripcionEstado() { }

    /**
     * Evalúa las fronteras temporales exactas: los instantes de fin ya no pertenecen al periodo anterior.
     * La gracia aplica exclusivamente a los periodos PAGADA, nunca a una prueba.
     * @param modalidad origen del acceso
     * @param pruebaFin fin absoluto de la prueba, si corresponde
     * @param periodoFin fin absoluto del periodo pagado, si corresponde
     * @param ahora instante absoluto de evaluación proveniente del Clock
     * @param diasGracia duración de gracia para pagos vencidos
     * @return estado vigente en el instante indicado
     */
    public static EstadoSuscripcion calcular(Modalidad modalidad, Instant pruebaFin,
            Instant periodoFin, Instant ahora, int diasGracia) {
        Objects.requireNonNull(modalidad);
        Objects.requireNonNull(ahora);
        if (diasGracia < 0) throw new IllegalArgumentException("Los días de gracia no pueden ser negativos.");
        return switch (modalidad) {
            case PILOTO -> EstadoSuscripcion.PILOTO;
            case PRUEBA -> pruebaFin != null && ahora.isBefore(pruebaFin)
                    ? EstadoSuscripcion.EN_PRUEBA : EstadoSuscripcion.VENCIDA;
            case PAGADA -> {
                if (periodoFin != null && ahora.isBefore(periodoFin)) yield EstadoSuscripcion.ACTIVA;
                Instant finGracia = periodoFin == null ? null : periodoFin.plus(Duration.ofDays(diasGracia));
                yield finGracia != null && ahora.isBefore(finGracia)
                        ? EstadoSuscripcion.EN_GRACIA : EstadoSuscripcion.VENCIDA;
            }
        };
    }

    /**
     * Redondea hacia arriba los días de calendario de 24 horas restantes, sin devolver negativos.
     * @param limite instante absoluto que cierra el periodo operativo
     * @param ahora instante absoluto del Clock
     * @return días completos y fracción restante redondeados hacia arriba, o cero tras el límite
     */
    public static int diasRestantes(Instant limite, Instant ahora) {
        Objects.requireNonNull(limite);
        Objects.requireNonNull(ahora);
        if (!ahora.isBefore(limite)) return 0;
        Duration restante = Duration.between(ahora, limite);
        long dias = restante.toDays();
        // Redondeo hacia arriba sin perder fracciones de segundo (revisión Codex 175-6).
        return Math.toIntExact(restante.minusDays(dias).isZero() ? dias : dias + 1);
    }

    /**
     * Calcula el periodo pagado desde ahora o desde el vencimiento vigente, sumando meses locales.
     * @param ahora instante absoluto actual del Clock
     * @param periodoFin fin del periodo anterior, si aún está vigente
     * @param meses meses de calendario adquiridos, entre uno y doce
     * @param zona zona horaria configurada para el negocio
     * @return primer instante no cubierto por el nuevo pago
     * @throws IllegalArgumentException si meses no está entre uno y doce
     */
    public static Instant finDePago(Instant ahora, Instant periodoFin, int meses, ZoneId zona) {
        Objects.requireNonNull(ahora);
        Objects.requireNonNull(zona);
        if (meses < 1 || meses > 12) throw new IllegalArgumentException("Los meses deben estar entre uno y doce.");
        Instant inicio = periodoFin != null && ahora.isBefore(periodoFin) ? periodoFin : ahora;
        return inicio.atZone(zona).plusMonths(meses).toInstant();
    }
}
