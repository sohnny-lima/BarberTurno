package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

/** Integración PostgreSQL de suscripciones, autorización local y auditoría de plataforma. */
class SuscripcionIT extends SuscripcionPruebaBase {
    @Test
    void migracionExistente_yCatalogoPublico_conservanPilotoProYPrecios() throws Exception {
        assertThat(jdbc.queryForMap("select plan,modalidad from suscripcion where negocio_id=?", negocio))
                .containsEntry("plan", "PRO").containsEntry("modalidad", "PILOTO");
        var catalogo = http(anonima(), "GET", "/api/planes", null);
        assertThat(catalogo.statusCode()).isEqualTo(200);
        var json = mapper.readTree(catalogo.body());
        assertThat(json.get("registroAbierto").asBoolean()).isTrue();
        assertThat(json.get("diasPrueba").asInt()).isEqualTo(7);
        assertThat(json.get("planes").size()).isEqualTo(2);
    }

    @Test
    void iniciarPrueba_desdePiloto_cambiaEstadoYAudita() throws Exception {
        var propietario = cuenta("propietario", Rol.ADMIN);
        miembro(propietario, negocio, RolNegocio.PROPIETARIO);
        var plataformaHttp = sesion(plataforma);
        long auditoriasAntes = conteoAuditoria("INICIAR_PRUEBA");
        var respuesta = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/prueba", null);
        assertThat(respuesta.statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForMap("select plan,modalidad,prueba_por from suscripcion where negocio_id=?", negocio))
                .containsEntry("plan", "PLUS").containsEntry("modalidad", "PRUEBA")
                .containsEntry("prueba_por", propietario.getId());
        assertThat(conteoAuditoria("INICIAR_PRUEBA")).isEqualTo(auditoriasAntes + 1);
        assertThat(http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/prueba", null)
                .statusCode()).isEqualTo(409);
        assertThat(conteoAuditoria("INICIAR_PRUEBA")).isEqualTo(auditoriasAntes + 1);
    }

    @Test
    void registrarPago_calculaImporteReactivayAudita_yCambioDePlanSeRegistra() throws Exception {
        var plataformaHttp = sesion(plataforma);
        long pagosAntes = conteoAuditoria("REGISTRAR_PAGO");
        long cambiosAntes = conteoAuditoria("CAMBIAR_PLAN");
        var pago = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/pagos",
                """
                        {"plan":"PLUS","meses":2,"medio":"YAPE","referencia":"OP-TEST-1"}
                        """);
        assertThat(pago.statusCode()).isEqualTo(201);
        assertThat(jdbc.queryForMap("select p.plan, s.modalidad, p.monto_centimos, p.meses from pago_suscripcion p join suscripcion s using (negocio_id)"))
                .containsEntry("plan", "PLUS").containsEntry("modalidad", "PAGADA");
        assertThat(jdbc.queryForObject("select monto_centimos from pago_suscripcion", Integer.class)).isEqualTo(8000);
        assertThat(conteoAuditoria("REGISTRAR_PAGO")).isEqualTo(pagosAntes + 1);
        assertThat(http(plataformaHttp, "PATCH", "/api/plataforma/negocios/" + negocio + "/suscripcion",
                "{\"plan\":\"PRO\"}").statusCode()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select plan from suscripcion where negocio_id=?", String.class, negocio))
                .isEqualTo("PRO");
        assertThat(conteoAuditoria("CAMBIAR_PLAN")).isEqualTo(cambiosAntes + 1);
    }

    @Test
    void registrarPago_proAunNoVendible_rechazaSinPagoNiAuditoria() throws Exception {
        var plataformaHttp = sesion(plataforma);
        long auditoriasAntes = conteoAuditoria("REGISTRAR_PAGO");
        var respuesta = http(plataformaHttp, "POST", "/api/plataforma/negocios/" + negocio + "/suscripcion/pagos",
                """
                        {"plan":"PRO","meses":1,"medio":"TRANSFERENCIA"}
                        """);
        assertThat(respuesta.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(respuesta.body()).get("codigo").asString()).isEqualTo("CONFLICTO");
        assertThat(jdbc.queryForObject("select count(*) from pago_suscripcion", Long.class)).isZero();
        assertThat(conteoAuditoria("REGISTRAR_PAGO")).isEqualTo(auditoriasAntes);
    }

    @Test
    void propietarioAjeno_recibe404_encargadoNoCancelaYBarberoNoLee() throws Exception {
        long otroNegocio = crearNegocioPiloto("otro");
        Usuario propietarioA = cuenta("propietario-a", Rol.ADMIN);
        Usuario propietarioB = cuenta("propietario-b", Rol.ADMIN);
        Usuario encargado = cuenta("encargado", Rol.ADMIN);
        Usuario barbero = cuenta("barbero", Rol.BARBERO);
        miembro(propietarioA, negocio, RolNegocio.PROPIETARIO);
        miembro(propietarioB, otroNegocio, RolNegocio.PROPIETARIO);
        miembro(encargado, negocio, RolNegocio.ENCARGADO);
        miembro(barbero, negocio, RolNegocio.BARBERO);
        var propietarioAHttp = sesion(propietarioA);
        var propietarioBHttp = sesion(propietarioB);
        var encargadoHttp = sesion(encargado);
        var barberoHttp = sesion(barbero);
        assertThat(http(propietarioAHttp, "GET", "/api/n/otro/suscripcion", null).statusCode()).isEqualTo(404);
        assertThat(http(propietarioAHttp, "POST", "/api/n/otro/suscripcion/cancelacion", null).statusCode())
                .isEqualTo(404);
        assertThat(http(encargadoHttp, "POST", "/api/n/barberturno/suscripcion/cancelacion", null).statusCode())
                .isEqualTo(403);
        assertThat(http(barberoHttp, "GET", "/api/n/barberturno/suscripcion", null).statusCode()).isEqualTo(403);
        assertThat(http(propietarioBHttp, "GET", "/api/n/otro/suscripcion", null).statusCode()).isEqualTo(200);
        assertThat(http(propietarioBHttp, "POST", "/api/n/otro/suscripcion/cancelacion", null).statusCode())
                .isEqualTo(204);
        assertThat(http(propietarioBHttp, "POST", "/api/n/otro/suscripcion/cancelacion", null).statusCode())
                .isEqualTo(204);
        assertThat(jdbc.queryForObject("select cancelada from suscripcion where negocio_id=?", Boolean.class,
                otroNegocio)).isTrue();
    }

    @Test
    void plataformaCrearNegocio_nacePilotoPro() throws Exception {
        var respuesta = http(sesion(plataforma), "POST", "/api/plataforma/negocios",
                """
                        {"nombre":"Nuevo ficticio","slug":"nuevo-ficticio","correoPropietario":"dueno@ejemplo.test"}
                        """);
        assertThat(respuesta.statusCode()).isEqualTo(201);
        assertThat(jdbc.queryForMap("""
                select s.plan,s.modalidad from suscripcion s join negocio n on n.id=s.negocio_id
                where n.slug='nuevo-ficticio'
                """)).containsEntry("plan", "PRO").containsEntry("modalidad", "PILOTO");
    }

    private long conteoAuditoria(String accion) {
        return jdbc.queryForObject("select count(*) from auditoria_plataforma where accion=?", Long.class, accion);
    }
}
