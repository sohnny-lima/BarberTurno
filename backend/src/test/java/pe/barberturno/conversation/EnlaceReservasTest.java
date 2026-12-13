package pe.barberturno.conversation;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Origen del botón «Reservar en la web» (V2-DA-184): solo un origen HTTPS puro genera enlace.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class EnlaceReservasTest {

    private static ConsultasConversacionService consultas(String origen) {
        var entidades = mock(EntityManager.class);
        var consulta = mock(Query.class);
        when(entidades.createNativeQuery(anyString(), any(Class.class))).thenReturn(consulta);
        when(consulta.getSingleResult()).thenReturn("norte");
        return new ConsultasConversacionService(entidades, null, null, null, null, null, null, null, origen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://web.ejemplo.test", "https://web.ejemplo.test/", "  https://web.ejemplo.test  "})
    void origenHttps_enlazaConLaPaginaDeLaBarberia(String origen) {
        assertThat(consultas(origen).enlaceReservas()).contains("https://web.ejemplo.test/n/norte/reservar");
    }

    @Test
    void origenHttpsConPuerto_seConserva() {
        assertThat(consultas("https://web.ejemplo.test:8443").enlaceReservas())
                .contains("https://web.ejemplo.test:8443/n/norte/reservar");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "http://web.ejemplo.test", "https://", "https:web", "https://web.ejemplo.test/#inicio",
            "https://web.ejemplo.test?x=1", "https://web.ejemplo.test/app", "https://usuario:clave@web.ejemplo.test",
            "https://web ejemplo.test", "no es una url"})
    void origenNoValido_noOfreceEnlace(String origen) {
        assertThat(consultas(origen).enlaceReservas()).isEmpty();
    }
}
