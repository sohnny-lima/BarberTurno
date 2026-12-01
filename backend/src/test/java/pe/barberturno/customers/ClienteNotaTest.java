package pe.barberturno.customers;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pe.barberturno.common.error.*;
import pe.barberturno.users.*;
import static org.assertj.core.api.Assertions.*;

class ClienteNotaTest {
    final Instant ahora = Instant.parse("2026-11-30T14:00:00Z");
    final Usuario autor = new Usuario("Equipo ficticio", "equipo@ejemplo.test", null, "hash", Rol.ADMIN, ahora, ahora);

    @Test void guardaTextoLiteralYFecha_yBlancoONuloRetiranLaNota() {
        var ficha = new Cliente(autor, ahora);
        ficha.anotar("  Prefiere tijera\nSin productos  ", autor, ahora);
        assertThat(ficha.getNotaEquipo()).isEqualTo("  Prefiere tijera\nSin productos  ");
        assertThat(ficha.getNotaActualizadaEn()).isEqualTo(ahora);
        ficha.anotar(" \n\t", autor, ahora.plusSeconds(1));
        assertThat(ficha.getNotaEquipo()).isNull();
        assertThat(ficha.getNotaActualizadaEn()).isEqualTo(ahora.plusSeconds(1));
        ficha.anotar(null, autor, ahora);
        assertThat(ficha.getNotaEquipo()).isNull();
    }
    @Test void limite500_yRechaza501SinCambiarContenido() {
        var ficha = new Cliente(autor, ahora);
        ficha.anotar("x".repeat(500), autor, ahora);
        assertThatThrownBy(() -> ficha.anotar("x".repeat(501), autor, ahora)).isInstanceOf(NegocioException.class);
        assertThat(ficha.getNotaEquipo()).hasSize(500);
    }
    @Test void anonimizadaNoAdmiteAnotarNiBorrar() {
        var ficha = new Cliente(autor, ahora);
        assertThat(ficha.isAnonimizada()).isFalse();
        ReflectionTestUtils.setField(ficha, "anonimizadaEn", ahora);
        assertThat(ficha.isAnonimizada()).isTrue();
        assertThatThrownBy(() -> ficha.anotar("Preferencia", autor, ahora)).isInstanceOf(NegocioException.class);
        assertThatThrownBy(() -> ficha.anotar(null, autor, ahora)).isInstanceOf(NegocioException.class);
    }
    @Test void exigeAutorEInstante() {
        var ficha = new Cliente(autor, ahora);
        assertThatThrownBy(() -> ficha.anotar("Texto", null, ahora)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ficha.anotar("Texto", autor, null)).isInstanceOf(NullPointerException.class);
    }
    @Test void dtoAnonimizadoOmiteNotaYPermisoAunqueElActorSeaDelEquipo() {
        var ficha = new Cliente(autor, ahora);
        ReflectionTestUtils.setField(ficha, "id", 77L);
        ficha.anotar("Preferencia ficticia", autor, ahora);
        assertThat(pe.barberturno.customers.dto.ClienteDto.desde(ficha, true).puedeAnotar()).isTrue();
        ReflectionTestUtils.setField(ficha, "anonimizadaEn", ahora);
        var dto = pe.barberturno.customers.dto.ClienteDto.desde(ficha, true);
        assertThat(dto.puedeAnotar()).isNull();
        assertThat(dto.notaEquipo()).isNull();
        assertThat(dto.notaActualizadaEn()).isNull();
    }
}
