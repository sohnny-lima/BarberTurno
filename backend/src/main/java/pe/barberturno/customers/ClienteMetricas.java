package pe.barberturno.customers;

import java.time.Instant;

/**
 * Proyección escalar de una consulta agregada de reservas por ficha dentro del negocio actual (V2-DA-136).
 * @param clienteId identificador local de la ficha
 * @param citas total de reservas de la ficha en todos los estados
 * @param completadas total de reservas en estado {@code COMPLETADA}
 * @param inasistencias total de reservas en estado {@code NO_ASISTIO}
 * @param canceladas total de reservas en estado {@code CANCELADA}
 * @param ultimaVisita instante del inicio más reciente en estado {@code COMPLETADA}, o {@code null}
 * @param proximaCita instante del próximo inicio futuro en estado {@code PENDIENTE} o {@code CONFIRMADA}, o {@code null}
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record ClienteMetricas(long clienteId, long citas, long completadas, long inasistencias,
        long canceladas, Instant ultimaVisita, Instant proximaCita) {
}
