package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import pe.barberturno.users.Rol;

/** Integración PostgreSQL del alta pública, sesión, prueba única y serialización por cuenta. */
class RegistroNegocioIT extends SuscripcionPruebaBase {
    @Test
    void altaPublica_atomicaCreaCuentaNegocioPropietarioPruebaYSesion() throws Exception {
        var visitante = anonima();
        var respuesta = http(visitante, "POST", "/api/registro-negocio", registro("nuevo", "duena"));
        assertThat(respuesta.statusCode()).isEqualTo(201);
        var body = mapper.readTree(respuesta.body());
        assertThat(body.get("slug").asString()).isEqualTo("nuevo");
        assertThat(body.get("nombre").asString()).isEqualTo("Barbería ficticia");
        var usuario = usuarios.findByCorreo("duena@ejemplo.test").orElseThrow();
        assertThat(passwords.matches("ClaveDueña123", usuario.getPasswordHash())).isTrue();
        assertThat(usuario.getPrivacidadAceptadaEn()).isEqualTo(reloj.instant());
        long id = jdbc.queryForObject("select id from negocio where slug='nuevo'", Long.class);
        assertThat(jdbc.queryForObject("""
                select count(*) from membresia
                where negocio_id=? and usuario_id=? and rol='PROPIETARIO' and estado='ACTIVA'
                """, Long.class, id, usuario.getId())).isEqualTo(1);
        assertThat(jdbc.queryForMap("select plan,modalidad,prueba_inicio,prueba_fin,prueba_por from suscripcion where negocio_id=?", id))
                .containsEntry("plan", "PLUS").containsEntry("modalidad", "PRUEBA")
                .containsEntry("prueba_inicio", java.sql.Timestamp.from(reloj.instant()))
                .containsEntry("prueba_fin", java.sql.Timestamp.from(reloj.instant().plusSeconds(7 * 86400L)))
                .containsEntry("prueba_por", usuario.getId());
        var sesion = http(visitante, "GET", "/api/auth/sesion", null);
        assertThat(sesion.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(sesion.body()).get("id").asLong()).isEqualTo(usuario.getId());
    }

    @Test
    void altaSlugDuplicadoYCorreoDuplicado_devuelven409SinFilasParciales() throws Exception {
        var visitante = anonima();
        assertThat(http(visitante, "POST", "/api/registro-negocio", registro("ocupado", "primera"))
                .statusCode()).isEqualTo(201);
        var slugDuplicado = anonima();
        assertThat(http(slugDuplicado, "POST", "/api/registro-negocio", registro("ocupado", "segunda"))
                .statusCode()).isEqualTo(409);
        assertThat(usuarios.findByCorreo("segunda@ejemplo.test")).isEmpty();
        var correoDuplicado = anonima();
        assertThat(http(correoDuplicado, "POST", "/api/registro-negocio", registro("otro-slug", "primera"))
                .statusCode()).isEqualTo(409);
        assertThat(jdbc.queryForObject("select count(*) from negocio where slug in ('ocupado','otro-slug')", Long.class))
                .isEqualTo(1);
        assertThat(usuarios.findAll().stream().filter(u -> u.getCorreo().endsWith("@ejemplo.test")).count()).isEqualTo(2);
    }

    @Test
    void pruebaPrevia_bloqueaAltaAdicionalDeLaMismaCuenta() throws Exception {
        var propietario = cuenta("con-prueba", Rol.ADMIN);
        var sesion = sesion(propietario);
        assertThat(http(sesion, "POST", "/api/mis-negocios", nuevo("primero")).statusCode()).isEqualTo(201);
        var segunda = http(sesion, "POST", "/api/mis-negocios", nuevo("segundo"));
        assertThat(segunda.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(segunda.body()).get("codigo").asString()).isEqualTo("PRUEBA_YA_USADA");
        assertThat(jdbc.queryForObject("select count(*) from suscripcion where prueba_por=?", Long.class,
                propietario.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from negocio where slug in ('primero','segundo')", Long.class))
                .isEqualTo(1);
    }

    @Test
    void dosAltasSimultaneas_mismaCuentaSoloAbrenUnaPrueba() throws Exception {
        var propietario = cuenta("concurrente", Rol.ADMIN);
        var sesion = sesion(propietario);
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var resultados = List.of("carrera-a", "carrera-b").stream().map(slug -> hilos.submit(() -> {
                barrera.await(10, TimeUnit.SECONDS);
                return http(sesion, "POST", "/api/mis-negocios", nuevo(slug)).statusCode();
            })).toList();
            assertThat(List.of(resultados.get(0).get(30, TimeUnit.SECONDS),
                    resultados.get(1).get(30, TimeUnit.SECONDS))).containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from suscripcion where prueba_por=?", Long.class,
                propietario.getId())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from negocio where slug like 'carrera-%'", Long.class))
                .isEqualTo(1);
    }

    private String registro(String slug, String alias) {
        return """
                {"nombreNegocio":"Barbería ficticia","slug":"%s","nombre":"Dueña ficticia","correo":"%s@ejemplo.test",
                "telefono":null,"password":"ClaveDueña123","aceptaTerminos":true}
                """.formatted(slug, alias);
    }

    private String nuevo(String slug) {
        return "{\"nombreNegocio\":\"Barbería ficticia\",\"slug\":\"" + slug + "\"}";
    }
}
