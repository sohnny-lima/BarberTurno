package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

/**
 * Pruebas negativas de protección CSRF y de autorización por rol en los endpoints de escritura de suscripciones.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class SuscripcionCsrfIT extends SuscripcionPruebaBase {

    /**
     * Comprueba que cada uno de los seis endpoints de escritura rechaza con 403 una petición con sesión real
     * pero sin cabecera CSRF y no deja ninguna huella en las tablas de plataforma y suscripción.
     * @param tipoActor tipo de sesión requerida para la operación
     * @param metodo verbo HTTP del endpoint
     * @param ruta ruta del endpoint bajo prueba
     * @param cuerpo carga útil JSON válida, o {@code null} si no aplica
     * @throws Exception si falla la comunicación HTTP de prueba
     */
    @ParameterizedTest(name = "{1} {2} sin CSRF -> 403")
    @MethodSource("endpointsEscrituraSuscripcion")
    void escrituraSuscripcion_sinCabeceraCsrf_rechaza403SinHuella(
            TipoActor tipoActor, String metodo, String ruta, String cuerpo) throws Exception {
        Sesion sesionActiva = prepararEscenario(tipoActor);
        assertThat(csrf(sesionActiva)).isNotBlank();
        HuellaTablas antes = capturarHuella();

        HttpResponse<String> respuesta = enviarConCsrf(sesionActiva, metodo, ruta, cuerpo, null);

        assertThat(respuesta.statusCode()).isEqualTo(403);
        assertThat(mapper.readTree(respuesta.body()).path("codigo").asString()).isEqualTo("PROHIBIDO");
        assertThat(capturarHuella()).isEqualTo(antes);
    }

    /**
     * Comprueba que cada uno de los seis endpoints de escritura rechaza con 403 una petición con sesión real
     * y un token CSRF incorrecto y no deja ninguna huella en las tablas de plataforma y suscripción.
     * @param tipoActor tipo de sesión requerida para la operación
     * @param metodo verbo HTTP del endpoint
     * @param ruta ruta del endpoint bajo prueba
     * @param cuerpo carga útil JSON válida, o {@code null} si no aplica
     * @throws Exception si falla la comunicación HTTP de prueba
     */
    @ParameterizedTest(name = "{1} {2} con CSRF incorrecto -> 403")
    @MethodSource("endpointsEscrituraSuscripcion")
    void escrituraSuscripcion_conCsrfIncorrecto_rechaza403SinHuella(
            TipoActor tipoActor, String metodo, String ruta, String cuerpo) throws Exception {
        Sesion sesionActiva = prepararEscenario(tipoActor);
        String tokenInvalido = csrf(sesionActiva) + "-invalido";
        HuellaTablas antes = capturarHuella();

        HttpResponse<String> respuesta = enviarConCsrf(sesionActiva, metodo, ruta, cuerpo, tokenInvalido);

        assertThat(respuesta.statusCode()).isEqualTo(403);
        assertThat(mapper.readTree(respuesta.body()).path("codigo").asString()).isEqualTo("PROHIBIDO");
        assertThat(capturarHuella()).isEqualTo(antes);
    }

    /**
     * Comprueba que un propietario de negocio sin rol {@code ADMIN_PLATAFORMA} y con token CSRF válido
     * recibe 403 en los tres endpoints de escritura de plataforma sin alterar ninguna tabla.
     * @param metodo verbo HTTP del endpoint de plataforma
     * @param ruta ruta del endpoint de plataforma bajo prueba
     * @param cuerpo carga útil JSON válida, o {@code null} si no aplica
     * @throws Exception si falla la comunicación HTTP de prueba
     */
    @ParameterizedTest(name = "{0} {1} como propietario sin ADMIN_PLATAFORMA -> 403")
    @MethodSource("endpointsEscrituraPlataforma")
    void escrituraPlataforma_propietarioSinAdminPlataformaConCsrfValido_rechaza403SinHuella(
            String metodo, String ruta, String cuerpo) throws Exception {
        Sesion sesionPropietario = prepararEscenario(TipoActor.PROPIETARIO);
        assertThat(csrf(sesionPropietario)).isNotBlank();
        HuellaTablas antes = capturarHuella();

        HttpResponse<String> respuesta = http(sesionPropietario, metodo, ruta, cuerpo);

        assertThat(respuesta.statusCode()).isEqualTo(403);
        assertThat(mapper.readTree(respuesta.body()).path("codigo").asString()).isEqualTo("PROHIBIDO");
        assertThat(capturarHuella()).isEqualTo(antes);
    }

    private static Stream<Arguments> endpointsEscrituraSuscripcion() {
        return Stream.of(
                Arguments.of(
                        TipoActor.ANONIMO,
                        "POST",
                        "/api/registro-negocio",
                        """
                        {"nombreNegocio":"Barbería CSRF","slug":"csrf-registro","nombre":"Dueña ficticia",\
                        "correo":"csrf-registro@ejemplo.test","telefono":null,"password":"ClaveDueña123",\
                        "aceptaTerminos":true}
                        """),
                Arguments.of(
                        TipoActor.PROPIETARIO,
                        "POST",
                        "/api/mis-negocios",
                        """
                        {"nombreNegocio":"Barbería adicional","slug":"csrf-mis-negocios"}
                        """),
                Arguments.of(
                        TipoActor.PROPIETARIO,
                        "POST",
                        "/api/n/barberturno/suscripcion/cancelacion",
                        null),
                Arguments.of(
                        TipoActor.PLATAFORMA,
                        "POST",
                        "/api/plataforma/negocios/1/suscripcion/prueba",
                        null),
                Arguments.of(
                        TipoActor.PLATAFORMA,
                        "PATCH",
                        "/api/plataforma/negocios/1/suscripcion",
                        """
                        {"plan":"PLUS"}
                        """),
                Arguments.of(
                        TipoActor.PLATAFORMA,
                        "POST",
                        "/api/plataforma/negocios/1/suscripcion/pagos",
                        """
                        {"plan":"PLUS","meses":1,"medio":"YAPE","referencia":"OP-CSRF-001"}
                        """));
    }

    private static Stream<Arguments> endpointsEscrituraPlataforma() {
        return Stream.of(
                Arguments.of(
                        "POST",
                        "/api/plataforma/negocios/1/suscripcion/prueba",
                        null),
                Arguments.of(
                        "PATCH",
                        "/api/plataforma/negocios/1/suscripcion",
                        """
                        {"plan":"PLUS"}
                        """),
                Arguments.of(
                        "POST",
                        "/api/plataforma/negocios/1/suscripcion/pagos",
                        """
                        {"plan":"PLUS","meses":1,"medio":"YAPE","referencia":"OP-ROL-001"}
                        """));
    }

    private Sesion prepararEscenario(TipoActor tipoActor) throws Exception {
        Usuario propietario = cuenta("propietario-csrf", Rol.ADMIN);
        miembro(propietario, negocio, RolNegocio.PROPIETARIO);
        return switch (tipoActor) {
            case ANONIMO -> anonima();
            case PROPIETARIO -> sesion(propietario);
            case PLATAFORMA -> sesion(plataforma);
        };
    }

    private HttpResponse<String> enviarConCsrf(
            Sesion sesion, String metodo, String ruta, String cuerpo, String tokenCsrf) throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(20));
        if (tokenCsrf != null) {
            peticion.header("X-XSRF-TOKEN", tokenCsrf);
        }
        if (cuerpo != null) {
            peticion.header("Content-Type", "application/json");
        }
        return sesion.cliente().send(
                peticion.method(
                        metodo,
                        cuerpo == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(cuerpo)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HuellaTablas capturarHuella() {
        return new HuellaTablas(
                jdbc.queryForList("select * from usuario order by id"),
                jdbc.queryForList("select * from negocio order by id"),
                jdbc.queryForList("select * from membresia order by id"),
                jdbc.queryForList("select * from suscripcion order by negocio_id"),
                jdbc.queryForList("select * from pago_suscripcion order by id"),
                jdbc.queryForList("select * from auditoria_plataforma order by 1"));
    }

    private enum TipoActor {
        ANONIMO,
        PROPIETARIO,
        PLATAFORMA
    }

    private record HuellaTablas(
            List<Map<String, Object>> usuarios,
            List<Map<String, Object>> negocios,
            List<Map<String, Object>> membresias,
            List<Map<String, Object>> suscripciones,
            List<Map<String, Object>> pagosSuscripcion,
            List<Map<String, Object>> auditoriasPlataforma) {
    }
}
