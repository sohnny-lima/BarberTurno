package pe.barberturno.conversation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import pe.barberturno.whatsapp.ProcesadorEventosWhatsApp;
import pe.barberturno.whatsapp.WhatsAppSalidaPruebaBase;
import tools.jackson.databind.JsonNode;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Botón «Reservar en la web» de extremo a extremo con un origen HTTPS configurado (V2-DA-184): la lista de
 * servicios sale primero y el enlace lleva a la barbería del canal que recibió el mensaje.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@TestPropertySource(properties = "barberturno.whatsapp.conversacion.url-web=https://web.ejemplo.test/")
class ReservaWebConversacionIT extends WhatsAppSalidaPruebaBase {

    @Autowired
    private ProcesadorEventosWhatsApp procesador;

    private JsonNode pulsarReservar(long negocioId, String numero) {
        String wamid = ConversacionPruebas.nuevoWamid();
        var cuerpo = ConversacionPruebas.cuerpoInteractivo(mapper, numero, WA_CLIENTE, "Cliente Ficticio",
                "m:RESERVAR", true, wamid, reloj.instant());
        ConversacionPruebas.insertarEvento(sql, mapper, "m:" + wamid, numero, cuerpo, reloj.instant());
        procesador.procesarLote();
        return ConversacionPruebas.leerUltimoMensajeSaliente(ejecutor, sql, mapper, negocioId, WA_CLIENTE).interactivo();
    }

    @Test
    void reservar_cadaBarberiaRecibeElEnlaceDeSuPropiaPagina() {
        for (var caso : java.util.Map.of(a, NUMERO_A, b, NUMERO_B).entrySet()) {
            var boton = pulsarReservar(caso.getKey(), caso.getValue());
            String slug = ejecutor.ejecutar(caso.getKey(), () ->
                    sql.queryForObject("SELECT slug FROM negocio WHERE id = ?", String.class, caso.getKey()));
            assertThat(boton.path("type").asString()).isEqualTo("cta_url");
            assertThat(boton.path("action").path("parameters").path("url").asString())
                    .isEqualTo("https://web.ejemplo.test/n/" + slug + "/reservar");
            var tipos = ejecutor.ejecutar(caso.getKey(), () -> sql.queryForList("""
                    SELECT contenido->'interactivo'->>'type' FROM mensaje_whatsapp
                    WHERE negocio_id = ? AND direccion = 'SALIENTE' ORDER BY id
                    """, String.class, caso.getKey()));
            assertThat(tipos).containsExactly("list", "cta_url");
        }
    }
}
