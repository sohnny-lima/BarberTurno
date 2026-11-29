package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

/**
 * Integración PostgreSQL de la consulta de historial de pagos en plataforma y de la frontera temporal
 * entre el periodo de gracia y el vencimiento de una suscripción pagada.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class SuscripcionPlataformaIT extends SuscripcionPruebaBase {

    /**
     * Comprueba que {@code GET /api/plataforma/negocios/{id}/suscripcion} tras registrar dos pagos devuelve
     * el historial completo (importe, meses, medio, referencia y periodo) ordenado del más reciente al más
     * antiguo, y responde 404 para un negocio inexistente.
     * @throws Exception si falla la comunicación HTTP de prueba
     */
    @Test
    void consultarPlataforma_trasDosPagos_devuelveHistorialOrdenadoMasRecientePrimeroY404SiNoExiste()
            throws Exception {
        var plataformaHttp = sesion(plataforma);

        Instant instantePrimerPago = reloj.instant();
        Instant finPrimerPago = SuscripcionEstado.finDePago(
                instantePrimerPago, null, 1, TiempoNegocio.ZONA);
        var primerPago = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/pagos",
                """
                {"plan":"PLUS","meses":1,"medio":"YAPE","referencia":"OP-HIST-001"}
                """);
        assertThat(primerPago.statusCode()).isEqualTo(201);

        reloj.adelantar(Duration.ofHours(2));
        Instant instanteSegundoPago = reloj.instant();
        Instant finSegundoPago = SuscripcionEstado.finDePago(
                instanteSegundoPago, finPrimerPago, 3, TiempoNegocio.ZONA);
        var segundoPago = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/pagos",
                """
                {"plan":"PLUS","meses":3,"medio":"TRANSFERENCIA","referencia":"OP-HIST-002"}
                """);
        assertThat(segundoPago.statusCode()).isEqualTo(201);

        var consulta = http(plataformaHttp, "GET", "/api/plataforma/negocios/" + negocio + "/suscripcion", null);
        assertThat(consulta.statusCode()).isEqualTo(200);
        var cuerpo = mapper.readTree(consulta.body());
        assertThat(cuerpo.path("plan").asString()).isEqualTo("PLUS");
        assertThat(cuerpo.path("modalidad").asString()).isEqualTo("PAGADA");
        assertThat(cuerpo.path("estado").asString()).isEqualTo("ACTIVA");
        assertThat(cuerpo.path("operativa").asBoolean()).isTrue();
        assertThat(OffsetDateTime.parse(cuerpo.path("periodoFin").asString()))
                .isEqualTo(TiempoNegocio.aLima(finSegundoPago));

        var pagos = cuerpo.path("pagos");
        assertThat(pagos.size()).isEqualTo(2);

        var masReciente = pagos.get(0);
        assertThat(masReciente.path("plan").asString()).isEqualTo("PLUS");
        assertThat(masReciente.path("meses").asInt()).isEqualTo(3);
        assertThat(masReciente.path("montoCentimos").asInt()).isEqualTo(12000);
        assertThat(masReciente.path("moneda").asString()).isEqualTo("PEN");
        assertThat(masReciente.path("medio").asString()).isEqualTo("TRANSFERENCIA");
        assertThat(masReciente.path("referencia").asString()).isEqualTo("OP-HIST-002");
        assertThat(OffsetDateTime.parse(masReciente.path("periodoInicio").asString()))
                .isEqualTo(TiempoNegocio.aLima(finPrimerPago));
        assertThat(OffsetDateTime.parse(masReciente.path("periodoFin").asString()))
                .isEqualTo(TiempoNegocio.aLima(finSegundoPago));
        assertThat(OffsetDateTime.parse(masReciente.path("registradoEn").asString()))
                .isEqualTo(TiempoNegocio.aLima(instanteSegundoPago));

        var masAntiguo = pagos.get(1);
        assertThat(masAntiguo.path("plan").asString()).isEqualTo("PLUS");
        assertThat(masAntiguo.path("meses").asInt()).isEqualTo(1);
        assertThat(masAntiguo.path("montoCentimos").asInt()).isEqualTo(4000);
        assertThat(masAntiguo.path("moneda").asString()).isEqualTo("PEN");
        assertThat(masAntiguo.path("medio").asString()).isEqualTo("YAPE");
        assertThat(masAntiguo.path("referencia").asString()).isEqualTo("OP-HIST-001");
        assertThat(OffsetDateTime.parse(masAntiguo.path("periodoInicio").asString()))
                .isEqualTo(TiempoNegocio.aLima(instantePrimerPago));
        assertThat(OffsetDateTime.parse(masAntiguo.path("periodoFin").asString()))
                .isEqualTo(TiempoNegocio.aLima(finPrimerPago));
        assertThat(OffsetDateTime.parse(masAntiguo.path("registradoEn").asString()))
                .isEqualTo(TiempoNegocio.aLima(instantePrimerPago));

        assertThat(masReciente.path("id").asLong()).isGreaterThan(masAntiguo.path("id").asLong());

        var inexistente = http(plataformaHttp, "GET", "/api/plataforma/negocios/999999/suscripcion", null);
        assertThat(inexistente.statusCode()).isEqualTo(404);
        assertThat(mapper.readTree(inexistente.body()).path("codigo").asString()).isEqualTo("NO_ENCONTRADO");
    }

    /**
     * Comprueba que una suscripción {@code PAGADA} con {@code periodo_fin} vencido hace 1 día se encuentra
     * {@code EN_GRACIA}, sigue {@code operativa} y permite escrituras del personal (crear un servicio), y que
     * al cumplirse 3 días + 1 segundo desde {@code periodo_fin} pasa a {@code VENCIDA} y rechaza la misma
     * escritura con 409 {@code SUSCRIPCION_VENCIDA}.
     * @throws Exception si falla la comunicación HTTP de prueba
     */
    @Test
    void suscripcionPagada_vencidaUnDiaEstaEnGraciaYAdmiteEscrituras_aLosTresDiasMasUnSegundoVenceYRechaza409()
            throws Exception {
        Usuario propietario = cuenta("propietario-gracia", Rol.ADMIN);
        miembro(propietario, negocio, RolNegocio.PROPIETARIO);
        var propietarioHttp = sesion(propietario);
        var plataformaHttp = sesion(plataforma);

        var pago = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/pagos",
                """
                {"plan":"PLUS","meses":1,"medio":"YAPE","referencia":"OP-GRACIA-001"}
                """);
        assertThat(pago.statusCode()).isEqualTo(201);

        Instant periodoFin = reloj.instant().minus(Duration.ofDays(1));
        jdbc.update("""
                update suscripcion set modalidad='PAGADA', plan='PLUS', periodo_fin=?,
                    prueba_inicio=null, prueba_fin=null, cancelada=false, actualizada_en=?
                where negocio_id=?
                """, Timestamp.from(periodoFin), Timestamp.from(reloj.instant()), negocio);

        var estadoEnGracia = http(propietarioHttp, "GET", "/api/n/barberturno/suscripcion", null);
        assertThat(estadoEnGracia.statusCode()).isEqualTo(200);
        var jsonGracia = mapper.readTree(estadoEnGracia.body());
        assertThat(jsonGracia.path("modalidad").asString()).isEqualTo("PAGADA");
        assertThat(jsonGracia.path("estado").asString()).isEqualTo("EN_GRACIA");
        assertThat(jsonGracia.path("operativa").asBoolean()).isTrue();
        assertThat(jsonGracia.path("diasRestantes").asInt()).isEqualTo(2);

        var escrituraEnGracia = http(propietarioHttp, "POST", "/api/n/barberturno/servicios",
                """
                {"nombre":"Corte en gracia","descripcion":"Servicio ficticio durante gracia","duracionMin":30,"precio":25.00}
                """);
        assertThat(escrituraEnGracia.statusCode()).isEqualTo(201);
        assertThat(mapper.readTree(escrituraEnGracia.body()).path("nombre").asString()).isEqualTo("Corte en gracia");
        var serviciosEnGracia = http(propietarioHttp, "GET", "/api/n/barberturno/servicios", null);
        assertThat(serviciosEnGracia.statusCode()).isEqualTo(200);
        assertThat(serviciosEnGracia.body()).contains("Corte en gracia");

        reloj.adelantar(Duration.ofDays(2).plusSeconds(1));
        assertThat(Duration.between(periodoFin, reloj.instant())).isEqualTo(Duration.ofDays(3).plusSeconds(1));
        propietarioHttp = sesion(propietario);

        var estadoVencida = http(propietarioHttp, "GET", "/api/n/barberturno/suscripcion", null);
        assertThat(estadoVencida.statusCode()).isEqualTo(200);
        var jsonVencida = mapper.readTree(estadoVencida.body());
        assertThat(jsonVencida.path("modalidad").asString()).isEqualTo("PAGADA");
        assertThat(jsonVencida.path("estado").asString()).isEqualTo("VENCIDA");
        assertThat(jsonVencida.path("operativa").asBoolean()).isFalse();
        assertThat(jsonVencida.path("diasRestantes").asInt()).isZero();

        var escrituraVencida = http(propietarioHttp, "POST", "/api/n/barberturno/servicios",
                """
                {"nombre":"Corte tras gracia","descripcion":"Servicio ficticio bloqueado","duracionMin":30,"precio":25.00}
                """);
        assertThat(escrituraVencida.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(escrituraVencida.body()).path("codigo").asString())
                .isEqualTo("SUSCRIPCION_VENCIDA");
        var serviciosTrasVencida = http(propietarioHttp, "GET", "/api/n/barberturno/servicios", null);
        assertThat(serviciosTrasVencida.statusCode()).isEqualTo(200);
        assertThat(serviciosTrasVencida.body()).contains("Corte en gracia").doesNotContain("Corte tras gracia");
    }
}
