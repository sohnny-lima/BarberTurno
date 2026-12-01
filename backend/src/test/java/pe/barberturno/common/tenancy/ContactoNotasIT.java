package pe.barberturno.common.tenancy;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.barberturno.platform.*;
import static org.assertj.core.api.Assertions.*;

/** V2-UX3: HTTP real, rol de aplicación, RLS, privacidad y CSRF de las dos escrituras. */
class ContactoNotasIT extends PlataformaPruebaBase {
    String configuracion(String numero) {
        return """
                {"nombre":"Elegant ficticia","anticipacionCambioClienteMin":120,"horizonteDias":30,
                "limiteReservasActivas":3,"limiteBarberosActivos":10,"confirmacionManual":false,
                "toleranciaInicioMin":15,"whatsappPublico":%s}
                """.formatted(numero == null ? "null" : mapper.writeValueAsString(numero));
    }
    DatosNegocioPrueba escenario() {
        var d = en("a", () -> DatosNegocioPrueba.crear(jdbc, "notas"));
        jdbc.update("update usuario set password_hash=? where id in (?,?)", passwords.encode(CLAVE), d.cliente(), d.admin());
        membresias.save(new Membresia(a, d.admin(), RolNegocio.BARBERO, reloj.instant()));
        return d;
    }
    String rutaFicha(long id) { return "/api/n/a/clientes/" + id + "/nota"; }
    String rutaCita(long id) { return "/api/n/a/reservas/" + id + "/nota-cliente"; }
    String texto(String valor) { return mapper.createObjectNode().put("texto", valor).toString(); }
    void guardar(Sesion sesion, String ruta, String valor, int esperado) throws Exception {
        var r = http(sesion, "PUT", ruta, texto(valor), token(sesion));
        assertThat(r.statusCode()).as(r.body()).isEqualTo(esperado);
    }

    @Test void propietarioGuardaYBorraWhatsApp_publicoSoloActivo_yAislamiento() throws Exception {
        for (String numero : Arrays.asList("999111222", "", null)) {
            var r = http(titular, "PUT", "/api/n/a/configuracion", configuracion(numero), token(titular));
            assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
            var publico = http(anonima(), "GET", "/api/n/a/negocio", null, null);
            var valor = mapper.readTree(publico.body()).get("whatsappPublico");
            if (numero == null || numero.isEmpty()) assertThat(valor.isNull()).isTrue();
            else assertThat(valor.asString()).isEqualTo(numero);
        }
        assertThat(mapper.readTree(http(anonima(), "GET", "/api/n/b/negocio", null, null).body())
                .get("whatsappPublico").isNull()).isTrue();
        http(titular, "PUT", "/api/n/a/configuracion", configuracion("999111222"), token(titular));
        estado(a, "SUSPENDIDO");
        assertThat(http(anonima(), "GET", "/api/n/a/negocio", null, null).statusCode()).isEqualTo(404);
        assertThat(http(titular, "PUT", "/api/n/a/configuracion", configuracion("999111223"), token(titular)).statusCode()).isEqualTo(409);
    }

    @ParameterizedTest @ValueSource(strings = {"899111222", "99911122", "9991112222", "99911122a", "51999111222"})
    void whatsappInvalido_400_sinCambios(String numero) throws Exception {
        var r = http(titular, "PUT", "/api/n/a/configuracion", configuracion(numero), token(titular));
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select whatsapp_publico from negocio where id=?", String.class, a)).isNull();
    }

    @Test void whatsapp_encargadoBarberoYCliente403_sesionSinCsrfEIncorrecto403() throws Exception {
        escenario();
        for (var sesion : List.of(gestorLocal, login("admin-notas"), login("cliente-notas"))) {
            assertThat(http(sesion, "PUT", "/api/n/a/configuracion", configuracion("999111222"), token(sesion)).statusCode()).isEqualTo(403);
        }
        for (String csrf : Arrays.asList(null, "incorrecto")) {
            assertThat(http(titular, "PUT", "/api/n/a/configuracion", configuracion("999111222"), csrf).statusCode()).isEqualTo(403);
        }
    }

    @Test void propietarioYEncargado_guardanLeenYBorranNota_fechaDelReloj() throws Exception {
        var d = escenario();
        for (var sesion : List.of(titular, gestorLocal)) {
            guardar(sesion, rutaFicha(d.ficha()), "Prefiere tijera", 200);
            var r = http(sesion, "GET", "/api/n/a/clientes/" + d.ficha(), null, null);
            var dto = mapper.readTree(r.body());
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(dto.get("notaEquipo").asString()).isEqualTo("Prefiere tijera");
            assertThat(dto.get("puedeAnotar").asBoolean()).isTrue();
            assertThat(java.time.Instant.parse(dto.get("notaActualizadaEn").asString())).isEqualTo(reloj.instant());
            guardar(sesion, rutaCita(d.reserva()), "   ", 200);
            assertThat(en("a", () -> jdbc.queryForObject("select nota_equipo from cliente where id=?", String.class, d.ficha()))).isNull();
        }
    }

    @Test void barberoAsignado_leeYEscribeDesdeCita_noDesdeFicha_clienteNuncaRecibeNota() throws Exception {
        var d = escenario(); var barbero = login("admin-notas"); var cliente = login("cliente-notas");
        guardar(titular, rutaFicha(d.ficha()), "Preferencia privada", 200);
        var detalle = http(barbero, "GET", "/api/n/a/reservas/" + d.reserva(), null, null);
        assertThat(detalle.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(detalle.body()).get("cliente").get("notaEquipo").asString()).isEqualTo("Preferencia privada");
        guardar(barbero, rutaCita(d.reserva()), "Prefiere tijera", 200);
        guardar(barbero, rutaFicha(d.ficha()), "No autorizado", 403);
        for (String ruta : List.of("/api/n/a/reservas/" + d.reserva(), "/api/n/a/reservas/mias")) {
            var r = http(cliente, "GET", ruta, null, null);
            assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
            assertThat(r.body()).doesNotContain("notaEquipo", "notaActualizadaEn", "puedeAnotar", "Prefiere tijera");
        }
        guardar(cliente, rutaFicha(d.ficha()), "No autorizado", 403);
        guardar(cliente, rutaCita(d.reserva()), "No autorizado", 403);
        assertThat(http(cliente, "GET", "/api/n/a/clientes/" + d.ficha(), null, null).statusCode()).isEqualTo(403);
        var alta = http(cliente, "POST", "/api/n/b/clientes/alta", null, token(cliente));
        assertThat(alta.statusCode()).as(alta.body()).isEqualTo(201);
        assertThat(alta.body()).doesNotContain("notaEquipo", "notaActualizadaEn", "puedeAnotar");
    }

    @Test void barberoNoAsignado_404_yFichaDeMismaCuentaEnOtroNegocioIndependiente() throws Exception {
        var d = escenario();
        var otro = cuenta("otro-barbero");
        membresias.save(new Membresia(a, otro.getId(), RolNegocio.BARBERO, reloj.instant()));
        en("a", () -> jdbc.update("insert into barbero(usuario_id,nombre_visible,creado_en,actualizado_en) values (?,'Otro',?,?)",
                otro.getId(), java.sql.Timestamp.from(reloj.instant()), java.sql.Timestamp.from(reloj.instant())));
        var sesion = login("otro-barbero");
        guardar(titular, rutaFicha(d.ficha()), "Solo A", 200);
        guardar(sesion, rutaCita(d.reserva()), "No autorizado", 404);
        assertThat(http(sesion, "GET", "/api/n/a/reservas/" + d.reserva(), null, null).statusCode()).isEqualTo(404);
        long fichaB = en("b", () -> jdbc.queryForObject("""
                insert into cliente(usuario_id,nombre,creado_en,actualizado_en)
                select id,nombre,creado_en,actualizado_en from usuario where id=? returning id
                """, Long.class, d.cliente()));
        guardar(titular, "/api/n/b/clientes/" + fichaB + "/nota", "Solo B", 200);
        assertThat(en("a", () -> jdbc.queryForObject("select nota_equipo from cliente where id=?", String.class, d.ficha()))).isEqualTo("Solo A");
    }

    @Test void cuentaDeKusi_fichaYReservaDeElegant404_porRls() throws Exception {
        long elegant = alta("elegant"), kusi = alta("kusi");
        var duenoKusi = cuenta("dueno-kusi");
        membresias.save(new Membresia(kusi, duenoKusi.getId(), RolNegocio.PROPIETARIO, reloj.instant()));
        var d = en("elegant", () -> DatosNegocioPrueba.crear(jdbc, "elegant-nota"));
        var sesion = login("dueno-kusi");
        assertThat(en("kusi", () -> jdbc.queryForObject("select count(*) from cliente where id=?", Integer.class, d.ficha()))).isZero();
        guardar(sesion, "/api/n/kusi/clientes/" + d.ficha() + "/nota", "Ajena", 404);
        guardar(sesion, "/api/n/kusi/reservas/" + d.reserva() + "/nota-cliente", "Ajena", 404);
        assertThat(http(sesion, "GET", "/api/n/kusi/clientes/" + d.ficha(), null, null).statusCode()).isEqualTo(404);
        assertThat(elegant).isNotEqualTo(kusi);
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void ambasEscrituras_sesionValidaSinCsrfOConCsrfIncorrecto403(boolean incorrecto) throws Exception {
        var d = escenario();
        for (String ruta : List.of(rutaFicha(d.ficha()), rutaCita(d.reserva()))) {
            assertThat(http(titular, "PUT", ruta, texto("Rechazada"), incorrecto ? "incorrecto" : null).statusCode()).isEqualTo(403);
        }
        assertThat(en("a", () -> jdbc.queryForObject("select nota_equipo from cliente where id=?", String.class, d.ficha()))).isNull();
    }

    @Test void nota501_400_suspendidoSoloLee_yAnonimizarBorraLosTresCampos() throws Exception {
        var d = escenario();
        guardar(titular, rutaFicha(d.ficha()), "x".repeat(501), 400);
        guardar(titular, rutaCita(d.reserva()), "x".repeat(501), 400);
        guardar(titular, rutaFicha(d.ficha()), "x".repeat(500), 200);
        estado(a, "SUSPENDIDO");
        for (String ruta : List.of(rutaFicha(d.ficha()), rutaCita(d.reserva()))) {
            var r = http(titular, "PUT", ruta, texto("Cambio"), token(titular));
            assertThat(r.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(r.body()).get("codigo").asString()).isEqualTo("NEGOCIO_SUSPENDIDO");
        }
        assertThat(http(titular, "GET", "/api/n/a/clientes/" + d.ficha(), null, null).statusCode()).isEqualTo(200);
        estado(a, "ACTIVO");
        long sinCuenta = en("a", () -> jdbc.queryForObject("""
                insert into cliente(nombre,telefono,creado_en,actualizado_en) values ('Ficticio','999000003',?,?) returning id
                """, Long.class, java.sql.Timestamp.from(reloj.instant()), java.sql.Timestamp.from(reloj.instant())));
        guardar(titular, rutaFicha(sinCuenta), "Retirar al anonimizar", 200);
        var r = http(titular, "POST", "/api/n/a/clientes/" + sinCuenta + "/anonimizar", null, token(titular));
        assertThat(r.statusCode()).as(r.body()).isEqualTo(204);
        var fila = en("a", () -> jdbc.queryForMap("select nota_equipo,nota_actualizada_en,nota_actualizada_por from cliente where id=?", sinCuenta));
        assertThat(fila.values()).containsOnlyNulls();
        var anonimizada = http(titular, "GET", "/api/n/a/clientes/" + sinCuenta, null, null);
        assertThat(anonimizada.statusCode()).isEqualTo(200);
        assertThat(anonimizada.body()).doesNotContain("puedeAnotar", "notaEquipo", "notaActualizadaEn");
        guardar(titular, rutaFicha(sinCuenta), "No recuperable", 409);
    }
}
