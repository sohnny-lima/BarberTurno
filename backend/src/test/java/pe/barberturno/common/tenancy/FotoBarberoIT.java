package pe.barberturno.common.tenancy;

import java.awt.Color;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataAccessException;
import pe.barberturno.platform.*;
import pe.barberturno.support.FotosPrueba;
import static org.assertj.core.api.Assertions.*;

/** V2-DA-179…181: HTTP real, permisos, CSRF, caché y aislamiento de la foto del profesional. */
class FotoBarberoIT extends PlataformaPruebaBase {
    private static final byte[] NARANJA = FotosPrueba.imagen(800, 1000, Color.ORANGE, "jpg");
    private static final byte[] AZUL = FotosPrueba.imagen(800, 1000, Color.BLUE, "jpg");
    private DatosNegocioPrueba datos;
    private String ruta;

    @BeforeEach void escenario() {
        datos = en("a", () -> DatosNegocioPrueba.crear(jdbc, "foto"));
        jdbc.update("update usuario set password_hash=? where id in (?,?)", passwords.encode(CLAVE), datos.cliente(), datos.admin());
        membresias.save(new Membresia(a, datos.admin(), RolNegocio.BARBERO, reloj.instant()));
        ruta = "/api/n/a/barberos/" + datos.barbero() + "/foto";
    }

    private HttpResponse<byte[]> enviar(Sesion sesion, String metodo, String destino, String tipo, byte[] cuerpo, String csrf) throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + destino)).timeout(Duration.ofSeconds(20));
        if (csrf != null) peticion.header("X-XSRF-TOKEN", csrf);
        if (tipo != null) peticion.header("Content-Type", tipo);
        return sesion.cliente().send(peticion.method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(cuerpo)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }
    private String subir(Sesion sesion, byte[] foto) throws Exception {
        var r = enviar(sesion, "PUT", ruta, "image/jpeg", foto, token(sesion));
        assertThat(r.statusCode()).isEqualTo(200);
        return mapper.readTree(r.body()).get("foto").asString();
    }
    private HttpResponse<byte[]> ver(Sesion sesion, String destino) throws Exception {
        return enviar(sesion, "GET", destino, null, null, null);
    }
    private static String cache(HttpResponse<?> r) { return r.headers().firstValue("Cache-Control").orElse(""); }
    private long guardadas() { return en("a", () -> jdbc.queryForObject("select count(*) from barbero_foto", Long.class)); }

    @Test void gestores_subenCambianYQuitan_yElListadoPublicaLaVersion() throws Exception {
        String primera = subir(titular, NARANJA);
        var listado = mapper.readTree(http(anonima(), "GET", "/api/n/a/barberos", null, null).body());
        assertThat(listado.get(0).get("foto").asString()).isEqualTo(primera);
        assertThat(subir(titular, NARANJA)).isEqualTo(primera);
        String segunda = subir(gestorLocal, AZUL);
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(guardadas()).isOne();
        for (int vez = 0; vez < 2; vez++) {
            var r = enviar(gestorLocal, "DELETE", ruta, null, null, token(gestorLocal));
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(mapper.readTree(r.body()).has("foto")).isFalse();
        }
        assertThat(guardadas()).isZero();
        assertThat(ver(anonima(), ruta).statusCode()).isEqualTo(404);
        assertThat(mapper.readTree(http(anonima(), "GET", "/api/n/a/barberos", null, null).body()).get(0).has("foto")).isFalse();
    }

    @Test void lectura_esPublica_yLaCacheDependeDeLaVersion() throws Exception {
        String vigente = subir(titular, NARANJA);
        cuenta("sin-papel");
        for (var sesion : List.of(anonima(), login("sin-papel"), login("cliente-foto"), login("admin-foto"), titular)) {
            var r = ver(sesion, ruta + "?v=" + vigente);
            assertThat(r.statusCode()).isEqualTo(200);
            assertThat(r.headers().firstValue("Content-Type")).contains("image/jpeg");
            assertThat(r.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
            assertThat(cache(r)).contains("private", "max-age=3600").doesNotContain("public");
            assertThat(r.body()).startsWith(0xFF, 0xD8);
        }
        for (String destino : List.of(ruta, ruta + "?v=0000000000000000")) {
            assertThat(cache(ver(anonima(), destino))).isEqualTo("no-cache");
        }
    }

    @Test void revalidacion_304SiSigueIgual_yLaRetiradaYaNoSeSirve() throws Exception {
        String vigente = subir(titular, NARANJA);
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta + "?v=" + vigente))
                .header("If-None-Match", "\"" + vigente + "\"").build();
        var cliente = anonima().cliente();
        assertThat(cliente.send(peticion, HttpResponse.BodyHandlers.ofByteArray()).statusCode()).isEqualTo(304);
        enviar(titular, "DELETE", ruta, null, null, token(titular));
        assertThat(cliente.send(peticion, HttpResponse.BodyHandlers.ofByteArray()).statusCode()).isEqualTo(404);
    }

    @Test void barberiaSuspendida_ocultaLaFotoAlPublico_yNoAdmiteCambios() throws Exception {
        String vigente = subir(titular, NARANJA);
        estado(a, "SUSPENDIDO");
        assertThat(http(anonima(), "GET", "/api/n/a/barberos", null, null).statusCode()).isEqualTo(404);
        assertThat(ver(anonima(), ruta + "?v=" + vigente).statusCode()).isEqualTo(404);
        assertThat(enviar(titular, "PUT", ruta, "image/jpeg", AZUL, token(titular)).statusCode()).isEqualTo(409);
        assertThat(enviar(titular, "DELETE", ruta, null, null, token(titular)).statusCode()).isEqualTo(409);
        assertThat(guardadas()).isOne();
    }

    @Test void cambiosSimultaneos_dejanLaVersionDeLaImagenGuardada() throws Exception {
        for (int vuelta = 0; vuelta < 10; vuelta++) {
            boolean conBorrado = vuelta % 2 == 1;
            try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var uno = hilos.submit(() -> enviar(titular, "PUT", ruta, "image/jpeg", NARANJA, token(titular)).statusCode());
                var otro = hilos.submit(() -> (conBorrado
                        ? enviar(gestorLocal, "DELETE", ruta, null, null, token(gestorLocal))
                        : enviar(gestorLocal, "PUT", ruta, "image/jpeg", AZUL, token(gestorLocal))).statusCode());
                assertThat(List.of(uno.get(), otro.get())).containsOnly(200);
            }
            var filas = en("a", () -> jdbc.queryForList("""
                    select b.foto_version, left(encode(sha256(f.contenido),'hex'),16) as real
                    from barbero b left join barbero_foto f on f.barbero_id=b.id where b.id=?
                    """, datos.barbero()));
            assertThat(filas.getFirst().get("foto_version")).isEqualTo(filas.getFirst().get("real"));
        }
    }

    @Test void barberoClienteAnonimoYCsrf_noCambianNada() throws Exception {
        String vigente = subir(titular, NARANJA);
        var anonimo = anonima(); http(anonimo, "GET", "/api/auth/sesion", null, null);
        for (String metodo : List.of("PUT", "DELETE")) {
            String tipo = metodo.equals("PUT") ? "image/jpeg" : null;
            byte[] cuerpo = metodo.equals("PUT") ? AZUL : null;
            for (var sesion : List.of(login("admin-foto"), login("cliente-foto"))) {
                assertThat(enviar(sesion, metodo, ruta, tipo, cuerpo, token(sesion)).statusCode()).isEqualTo(403);
            }
            assertThat(enviar(anonimo, metodo, ruta, tipo, cuerpo, token(anonimo)).statusCode()).isEqualTo(401);
            for (String csrf : Arrays.asList(null, "incorrecto")) {
                assertThat(enviar(titular, metodo, ruta, tipo, cuerpo, csrf).statusCode()).isEqualTo(403);
            }
        }
        assertThat(ver(anonima(), ruta + "?v=" + vigente).statusCode()).isEqualTo(200);
    }

    @Test void perfilInactivo_soloLoVeLaGestion_sinCache() throws Exception {
        String vigente = subir(titular, NARANJA);
        en("a", () -> jdbc.update("update barbero set activo=false where id=?", datos.barbero()));
        for (var sesion : List.of(anonima(), login("cliente-foto"), login("admin-foto"))) {
            assertThat(ver(sesion, ruta + "?v=" + vigente).statusCode()).isEqualTo(404);
        }
        var r = ver(titular, ruta + "?v=" + vigente);
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(cache(r)).isEqualTo("no-store");
    }

    @Test void otraBarberia_noVeNiCambiaLaFoto() throws Exception {
        String vigente = subir(titular, NARANJA);
        String ajena = "/api/n/b/barberos/" + datos.barbero() + "/foto";
        assertThat(ver(anonima(), ajena + "?v=" + vigente).statusCode()).isEqualTo(404);
        assertThat(enviar(titular, "PUT", ajena, "image/jpeg", AZUL, token(titular)).statusCode()).isEqualTo(404);
        assertThat(enviar(titular, "DELETE", ajena, null, null, token(titular)).statusCode()).isEqualTo(404);
        assertThat(en("b", () -> jdbc.queryForObject("select count(*) from barbero_foto", Long.class))).isZero();
        assertThatThrownBy(() -> en("b", () -> jdbc.update(
                "insert into barbero_foto(negocio_id,barbero_id,contenido,actualizado_en) values (?,?,?,current_timestamp)",
                a, datos.barbero(), new byte[] {1}))).isInstanceOf(DataAccessException.class);
        assertThat(ver(anonima(), ruta + "?v=" + vigente).statusCode()).isEqualTo(200);
        assertThat(ver(anonima(), "/api/n/a/barberos/999999/foto").statusCode()).isEqualTo(404);
    }

    @Test void imagenInvalida_400_yOtroTipo_415_conservanLaAnterior() throws Exception {
        String vigente = subir(titular, NARANJA);
        for (byte[] mala : List.of(new byte[0], FotosPrueba.imagen(800, 1000, Color.RED, "png"),
                FotosPrueba.imagen(100, 100, Color.RED, "jpg"), new byte[3 * 1024 * 1024])) {
            var r = enviar(titular, "PUT", ruta, "image/jpeg", mala, token(titular));
            assertThat(r.statusCode()).isEqualTo(400);
            assertThat(mapper.readTree(r.body()).get("codigo").asString()).isEqualTo("VALIDACION");
        }
        assertThat(enviar(titular, "PUT", ruta, "image/png", AZUL, token(titular)).statusCode()).isEqualTo(415);
        assertThat(ver(anonima(), ruta + "?v=" + vigente).statusCode()).isEqualTo(200);
    }
}
