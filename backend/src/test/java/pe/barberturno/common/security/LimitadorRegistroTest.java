package pe.barberturno.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import pe.barberturno.support.RelojAjustable;

/**
 * Ventanas fijas del limitador de registro (V2-DA-155/156) con un reloj controlado.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class LimitadorRegistroTest {
    private final RelojAjustable reloj = new RelojAjustable();

    @Test
    void ip_cincoEnQuinceMinutos_elSextoRechazaYAlVencerVuelveAAdmitir() {
        var limitador = new LimitadorRegistro(reloj, 5, 20, 3, 60, 3, 100);
        for (int i = 0; i < 5; i++) limitador.comprobarIp("10.0.0.1");
        assertThatThrownBy(() -> limitador.comprobarIp("10.0.0.1"))
                .isInstanceOfSatisfying(LimiteRegistroException.class,
                        e -> assertThat(e.segundosEspera()).isBetween(1L, 900L));
        limitador.comprobarIp("10.0.0.2");
        reloj.adelantar(Duration.ofMinutes(15));
        limitador.comprobarIp("10.0.0.1");
    }

    @Test
    void ip_limiteDiario_seAplicaAunqueVenzaLaVentanaCorta() {
        var limitador = new LimitadorRegistro(reloj, 5, 6, 3, 60, 3, 100);
        for (int i = 0; i < 5; i++) limitador.comprobarIp("10.0.0.1");
        reloj.adelantar(Duration.ofMinutes(16));
        limitador.comprobarIp("10.0.0.1");
        assertThatThrownBy(() -> limitador.comprobarIp("10.0.0.1")).isInstanceOf(LimiteRegistroException.class);
        reloj.adelantar(Duration.ofHours(24));
        limitador.comprobarIp("10.0.0.1");
    }

    @Test
    void correo_normalizado_cuentaMayusculasYEspaciosComoElMismo() {
        var limitador = new LimitadorRegistro(reloj, 5, 20, 3, 60, 3, 100);
        limitador.comprobarCorreo("Ana@Ejemplo.test");
        limitador.comprobarCorreo(" ana@ejemplo.test ");
        limitador.comprobarCorreo("ANA@EJEMPLO.TEST");
        assertThatThrownBy(() -> limitador.comprobarCorreo("ana@ejemplo.test"))
                .isInstanceOf(LimiteRegistroException.class);
        limitador.comprobarCorreo("otra@ejemplo.test");
    }

    @Test
    void global_yCuenta_sonIndependientesDeLasDemasClaves() {
        var limitador = new LimitadorRegistro(reloj, 5, 20, 3, 2, 1, 100);
        limitador.comprobarGlobal();
        limitador.comprobarGlobal();
        assertThatThrownBy(limitador::comprobarGlobal).isInstanceOf(LimiteRegistroException.class);
        limitador.comprobarCuenta(7);
        assertThatThrownBy(() -> limitador.comprobarCuenta(7)).isInstanceOf(LimiteRegistroException.class);
        limitador.comprobarCuenta(8);
        reloj.adelantar(Duration.ofHours(1));
        limitador.comprobarGlobal();
    }

    @Test
    void mapaLleno_purgaVencidas_yRechazaSiTodasSiguenVigentes() {
        var limitador = new LimitadorRegistro(reloj, 5, 20, 3, 1000, 3, 2);
        limitador.comprobarIp("10.0.0.1");
        limitador.comprobarIp("10.0.0.2");
        assertThatThrownBy(() -> limitador.comprobarIp("10.0.0.3")).isInstanceOf(LimiteRegistroException.class);
        reloj.adelantar(Duration.ofHours(25));
        limitador.comprobarIp("10.0.0.3");
    }

    @Test
    void reiniciar_vaciaContadores() {
        var limitador = new LimitadorRegistro(reloj, 1, 20, 3, 60, 3, 100);
        limitador.comprobarIp("10.0.0.1");
        limitador.reiniciar();
        limitador.comprobarIp("10.0.0.1");
    }
}
