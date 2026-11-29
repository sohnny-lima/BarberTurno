package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/**
 * Verifica fronteras exactas de vigencia y cálculo de periodos sin depender de persistencia.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class SuscripcionEstadoTest {
    private static final Instant FIN = Instant.parse("2026-03-10T12:00:00Z");

    @Test
    void calcular_piloto_sinFechas_permaneceOperativo() {
        assertThat(SuscripcionEstado.calcular(Modalidad.PILOTO, null, null, FIN, 3))
                .isEqualTo(EstadoSuscripcion.PILOTO);
    }

    @Test
    void calcular_prueba_igualAFin_yaVence() {
        assertThat(SuscripcionEstado.calcular(Modalidad.PRUEBA, FIN, null, FIN.minusNanos(1), 3))
                .isEqualTo(EstadoSuscripcion.EN_PRUEBA);
        assertThat(SuscripcionEstado.calcular(Modalidad.PRUEBA, FIN, null, FIN, 3))
                .isEqualTo(EstadoSuscripcion.VENCIDA);
    }

    @Test
    void calcular_pago_enLimitesDePeriodo_yGracia() {
        Instant finGracia = FIN.plusSeconds(3 * 24 * 60 * 60L);
        assertThat(SuscripcionEstado.calcular(Modalidad.PAGADA, null, FIN, FIN.minusNanos(1), 3))
                .isEqualTo(EstadoSuscripcion.ACTIVA);
        assertThat(SuscripcionEstado.calcular(Modalidad.PAGADA, null, FIN, FIN, 3))
                .isEqualTo(EstadoSuscripcion.EN_GRACIA);
        assertThat(SuscripcionEstado.calcular(Modalidad.PAGADA, null, FIN, finGracia.minusNanos(1), 3))
                .isEqualTo(EstadoSuscripcion.EN_GRACIA);
        assertThat(SuscripcionEstado.calcular(Modalidad.PAGADA, null, FIN, finGracia, 3))
                .isEqualTo(EstadoSuscripcion.VENCIDA);
    }

    @Test
    void diasRestantes_fraccionYVencimiento_redondeaYLimitaACero() {
        assertThat(SuscripcionEstado.diasRestantes(FIN.plusSeconds(1), FIN)).isEqualTo(1);
        assertThat(SuscripcionEstado.diasRestantes(FIN, FIN)).isZero();
        assertThat(SuscripcionEstado.diasRestantes(FIN.minusSeconds(1), FIN)).isZero();
        assertThat(SuscripcionEstado.diasRestantes(FIN.plusMillis(500), FIN)).isEqualTo(1);
        assertThat(SuscripcionEstado.diasRestantes(FIN.plus(java.time.Duration.ofDays(1)).plusMillis(500), FIN)).isEqualTo(2);
        assertThat(SuscripcionEstado.diasRestantes(FIN.plus(java.time.Duration.ofDays(1)), FIN)).isEqualTo(1);
    }

    @Test
    void finDePago_periodoVigenteY31Enero_usaMesesDeCalendario() {
        ZoneId lima = ZoneId.of("America/Lima");
        Instant ahora = Instant.parse("2026-01-20T12:00:00Z");
        Instant periodoVigente = Instant.parse("2026-02-01T15:00:00Z");
        assertThat(SuscripcionEstado.finDePago(ahora, periodoVigente, 1, lima))
                .isEqualTo(periodoVigente.atZone(lima).plusMonths(1).toInstant());

        Instant treintaYUno = Instant.parse("2026-01-31T16:00:00Z");
        assertThat(SuscripcionEstado.finDePago(treintaYUno, null, 1, lima))
                .isEqualTo(Instant.parse("2026-02-28T16:00:00Z"));
    }

    @Test
    void finDePago_mesesFueraDeRango_rechaza() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SuscripcionEstado.finDePago(FIN, null, 13, ZoneId.of("America/Lima")));
    }
}
