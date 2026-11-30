package pe.barberturno.auth.recuperacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.core.read.ListAppender;

class SeleccionEnvioCorreoTest {
    @Test
    void seleccion_smtpConfigurado_tienePrioridadSobreBuzonLocal() {
        assertThat(ConfiguracionRecuperacionCorreo.smtpDisponible("smtp.ejemplo.test")).isTrue();
        assertThat(ConfiguracionRecuperacionCorreo.buzonDisponible(
                "smtp.ejemplo.test", "/tmp/buzon")).isFalse();
    }

    @Test
    void seleccion_sinSmtpActivaBuzonSoloConDirectorio() {
        assertThat(ConfiguracionRecuperacionCorreo.buzonDisponible("", "/tmp/buzon")).isTrue();
        assertThat(ConfiguracionRecuperacionCorreo.buzonDisponible("", "")).isFalse();
        assertThat(ConfiguracionRecuperacionCorreo.smtpDisponible("  ")).isFalse();
    }

    @Test
    void correoBuzonLocal_escribeTextoCompletoEnArchivoTxt(@TempDir Path directorio) throws Exception {
        new CorreoBuzonLocal(directorio).enviar(
                "cliente@ejemplo.test", "Recuperación", "Enlace ficticio de prueba.");
        try (var archivos = Files.list(directorio)) {
            var archivo = archivos.findFirst().orElseThrow();
            assertThat(archivo.getFileName().toString()).endsWith(".txt");
            assertThat(Files.readString(archivo, StandardCharsets.UTF_8))
                    .contains("cliente@ejemplo.test", "Recuperación", "Enlace ficticio de prueba.");
        }
    }

    @Test
    void correoSmtp_enviaSoloElMensajeDeTextoPlano() {
        JavaMailSender remitente = mock(JavaMailSender.class);
        new CorreoSmtp(remitente, "avisos@ejemplo.test")
                .enviar("cliente@ejemplo.test", "Recuperación", "Texto de prueba.");
        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(remitente).send(captor.capture());
        assertThat(captor.getValue().getFrom()).isEqualTo("avisos@ejemplo.test");
        assertThat(captor.getValue().getTo()).containsExactly("cliente@ejemplo.test");
        assertThat(captor.getValue().getText()).isEqualTo("Texto de prueba.");
    }

    @Test
    void sinTransporte_elAvisoNoIncluyeCorreoNiToken() {
        Logger logger = (Logger) LoggerFactory.getLogger(CorreoNoConfigurado.class);
        Level anterior = logger.getLevel();
        var registros = new ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        registros.start();
        logger.addAppender(registros);
        try {
            new CorreoNoConfigurado().enviar(
                    "secreto@ejemplo.test", "asunto sensible", "token-ultra-secreto");
        } finally {
            logger.detachAppender(registros);
            logger.setLevel(anterior);
            registros.stop();
        }
        assertThat(registros.list).singleElement().satisfies(registro ->
                assertThat(registro.getFormattedMessage())
                        .isEqualTo("Recuperación solicitada, pero no hay correo configurado.")
                        .doesNotContain("secreto@", "token-ultra-secreto", "asunto sensible"));
    }
}
