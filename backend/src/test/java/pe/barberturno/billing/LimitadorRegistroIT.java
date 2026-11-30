package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import pe.barberturno.common.security.LimitadorRegistro;

/**
 * Limitador de intentos de registro con los valores reales de V2-DA-155 y peticiones HTTP con sesión real.
 * La IP de cada intento se simula con {@code X-Forwarded-For} (la aplicación usa la estrategia {@code framework}).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@TestPropertySource(properties = {
        "barberturno.seguridad.limite-registro.ip-15min=5", "barberturno.seguridad.limite-registro.ip-24h=20",
        "barberturno.seguridad.limite-registro.correo-1h=3", "barberturno.seguridad.limite-registro.global-1h=60",
        "barberturno.seguridad.limite-registro.cuenta-24h=3"})
class LimitadorRegistroIT extends SuscripcionPruebaBase {
    @Autowired LimitadorRegistro limitador;

    @BeforeEach
    void reiniciarLimitador() {
        limitador.reiniciar();
    }

    @Test
    void sextaAltaDesdeLaMismaIp_responde429ConRetryAfterSinCrearCuenta_yOtraIpSigue() throws Exception {
        for (int i = 1; i <= 5; i++) {
            assertThat(alta("10.0.0.1", "ip-" + i, "ip" + i).statusCode()).isEqualTo(201);
        }
        var rechazo = alta("10.0.0.1", "ip-6", "ip6");
        assertThat(rechazo.statusCode()).isEqualTo(429);
        assertThat(rechazo.headers().firstValue("Retry-After")).isPresent();
        assertThat(Long.parseLong(rechazo.headers().firstValue("Retry-After").orElseThrow())).isPositive();
        assertThat(rechazo.body()).contains("DEMASIADOS_INTENTOS").doesNotContain("ip6@ejemplo.test");
        assertThat(usuarios.findByCorreo("ip6@ejemplo.test")).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from negocio where slug='ip-6'", Integer.class)).isZero();
        assertThat(alta("10.0.0.2", "ip-7", "ip7").statusCode()).isEqualTo(201);
    }

    @Test
    void cuartoIntentoConElMismoCorreoDesdeIpsDistintas_responde429() throws Exception {
        assertThat(alta("10.1.0.1", "correo-1", "repetido").statusCode()).isEqualTo(201);
        assertThat(alta("10.1.0.2", "correo-2", "repetido").statusCode()).isEqualTo(409);
        assertThat(alta("10.1.0.3", "correo-3", "repetido").statusCode()).isEqualTo(409);
        var rechazo = alta("10.1.0.4", "correo-4", "repetido");
        assertThat(rechazo.statusCode()).isEqualTo(429);
        assertThat(rechazo.headers().firstValue("Retry-After")).isPresent();
    }

    @Test
    void topeGlobal_rechazaAunqueCadaIntentoVengaDeOtraIp() throws Exception {
        for (int i = 0; i < 60; i++) {
            assertThat(postAnonimo("10.2." + (i / 200) + "." + (i % 200 + 1), "/api/registro-negocio", "{}")
                    .statusCode()).isNotEqualTo(429);
        }
        assertThat(postAnonimo("10.3.0.1", "/api/registro-negocio", "{}").statusCode()).isEqualTo(429);
        assertThat(postAnonimo("10.3.0.2", "/api/n/barberturno/registro", "{}").statusCode()).isEqualTo(429);
    }

    @Test
    void altaDeNegocioPorCuenta_cuartoIntentoEn24h_responde429() throws Exception {
        var dueno = anonima();
        assertThat(post(dueno, "10.4.0.1", "/api/registro-negocio", cuerpoAlta("cuenta-0", "cuenta")).statusCode())
                .isEqualTo(201);
        for (int i = 1; i <= 3; i++) {
            assertThat(http(dueno, "POST", "/api/mis-negocios",
                    "{\"nombreNegocio\":\"Otra ficticia\",\"slug\":\"cuenta-" + i + "\"}").statusCode())
                    .isNotEqualTo(429);
        }
        assertThat(http(dueno, "POST", "/api/mis-negocios",
                "{\"nombreNegocio\":\"Otra ficticia\",\"slug\":\"cuenta-4\"}").statusCode()).isEqualTo(429);
    }

    @Test
    void ipBloqueadaParaAltas_noAfectaAlInicioDeSesion_yLaVentanaVence() throws Exception {
        for (int i = 1; i <= 5; i++) alta("10.5.0.1", "ses-" + i, "ses" + i);
        assertThat(alta("10.5.0.1", "ses-6", "ses6").statusCode()).isEqualTo(429);
        var login = postAnonimo("10.5.0.1", "/api/auth/login",
                "{\"correo\":\"ses1@ejemplo.test\",\"password\":\"ClaveDueña123\"}");
        assertThat(login.statusCode()).isNotEqualTo(429);
        reloj.adelantar(Duration.ofMinutes(16));
        assertThat(alta("10.5.0.1", "ses-6", "ses6").statusCode()).isEqualTo(201);
    }

    @Test
    void registroDeInvitado_sextoIntentoDesdeLaMismaIp_responde429() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(postAnonimo("10.6.0.1", "/api/invitaciones/token-ficticio-" + i + "/registro", "{}").statusCode())
                    .isNotEqualTo(429);
        }
        assertThat(postAnonimo("10.6.0.1", "/api/invitaciones/token-ficticio-6/registro", "{}").statusCode())
                .isEqualTo(429);
    }

    private HttpResponse<String> alta(String ip, String slug, String alias) throws Exception {
        return postAnonimo(ip, "/api/registro-negocio", cuerpoAlta(slug, alias));
    }

    private String cuerpoAlta(String slug, String alias) {
        return ("""
                {"nombreNegocio":"Barbería ficticia","slug":"%s","nombre":"Dueña ficticia","correo":"%s@ejemplo.test",
                "telefono":null,"password":"ClaveDueña123","aceptaTerminos":true}
                """).formatted(slug, alias);
    }

    private HttpResponse<String> postAnonimo(String ip, String ruta, String cuerpo) throws Exception {
        return post(anonima(), ip, ruta, cuerpo);
    }

    private HttpResponse<String> post(Sesion sesion, String ip, String ruta, String cuerpo) throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(20))
                .header("X-XSRF-TOKEN", csrf(sesion))
                .header("X-Forwarded-For", ip)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build();
        return sesion.cliente().send(peticion, HttpResponse.BodyHandlers.ofString());
    }
}
