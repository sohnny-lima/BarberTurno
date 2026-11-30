package pe.barberturno.auth.recuperacion;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ValidacionCorreoProduccionTest {
    @Test
    void produccion_conBuzonLocal_impideElArranque() {
        var propiedades = new CorreoPropiedades("", "/tmp/buzon", "");
        assertThatThrownBy(() -> ValidacionCorreoProduccion.validar(
                propiedades, true, "", "", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("El buzón local de recuperación no está permitido en prod.");
    }

    @Test
    void smtp_sinUrlPublicaImpideElArranqueSinRevelarConfiguracion() {
        var propiedades = new CorreoPropiedades("", "", "avisos@ejemplo.test");
        assertThatThrownBy(() -> ValidacionCorreoProduccion.validar(
                propiedades, false, "smtp.ejemplo.test", "usuario", "secreto-ficticio"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Debe configurarse una URL pública válida para recuperación.");
    }

    @Test
    void sinTransporteExterno_noExigeUrlPublica() {
        var propiedades = new CorreoPropiedades("", "", "");
        assertThatCode(() -> ValidacionCorreoProduccion.validar(
                propiedades, false, "", "", "")).doesNotThrowAnyException();
    }
}
