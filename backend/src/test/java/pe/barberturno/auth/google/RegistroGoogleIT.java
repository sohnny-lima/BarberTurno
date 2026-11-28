package pe.barberturno.auth.google;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración para el registro de clientes con Google en una barbería (Caso B, V2-DA-128).
 * Valida la creación atómica de la cuenta sin contraseña, la ficha local exclusiva en esa sede,
 * la identidad federada, el rechazo genérico en el login tradicional con contraseña (RN-25),
 * validaciones DTO de privacidad y teléfono, prevención de reutilización y unicidad del sujeto.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class RegistroGoogleIT extends GoogleAuthPruebaBase {

    @Test
    void registroValido_creaCuentaSinPassword_identidadYFichaSoloEnEsaBarberia() throws Exception {
        String correo = "cliente.b1@ejemplo.test";
        String sub = "sub-google-b1";
        String nombre = "Cliente Google B1";

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", sub, correo, nombre, null, null, exp));

        String cuerpo = "{\"telefono\":\"999111222\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(201);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("correo").asText()).isEqualTo(correo);
        assertThat(json.get("nombre").asText()).isEqualTo(nombre);
        assertThat(json.get("rol").asText()).isEqualTo("CLIENTE");

        // Emite BT_SESION y XSRF-TOKEN en la misma respuesta
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());

        // Cuenta creada en la tabla usuario sin contraseña (hash nulo)
        Usuario creado = usuarios.findByCorreo(correo).orElseThrow();
        assertThat(creado.getPasswordHash()).isNull();
        assertThat(creado.getTelefono()).isEqualTo("999111222");
        assertThat(creado.getRol()).isEqualTo(Rol.CLIENTE);
        assertThat(creado.getPrivacidadAceptadaEn()).isEqualTo(reloj.instant());

        // Identidad federada vinculada a la cuenta
        IdentidadExterna identidad = identidades.findByProveedorAndSujeto("GOOGLE", sub).orElseThrow();
        assertThat(identidad.getUsuario().getId()).isEqualTo(creado.getId());
        assertThat(identidad.getCorreoProveedor()).isEqualTo(correo);

        // Ficha local creada en el negocio 'a' de la ruta canónica
        long fichasEnA = jdbc.queryForObject(
                "SELECT count(*) FROM cliente WHERE negocio_id=? AND usuario_id=? AND activo=true",
                Long.class, a, creado.getId());
        assertThat(fichasEnA).isEqualTo(1L);

        // Garantía de aislamiento: NINGUNA ficha creada en el negocio 'b'
        long fichasEnB = jdbc.queryForObject(
                "SELECT count(*) FROM cliente WHERE negocio_id=? AND usuario_id=?",
                Long.class, b, creado.getId());
        assertThat(fichasEnB).isEqualTo(0L);
    }

    @Test
    void loginConPassword_cuentaSinPassword_daRechazoGenerico() throws Exception {
        String correo = "cliente.sinpass@ejemplo.test";
        String sub = "sub-sinpass";

        Sesion sesionRegistro = anonima();
        http(sesionRegistro, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesionRegistro, new PendienteGoogleEstado(
                "REGISTRO", sub, correo, "Sin Password", null, null, exp));

        HttpResponse<String> rReg = http(sesionRegistro, "POST", "/api/n/a/registro/google",
                "{\"telefono\":\"999222333\",\"aceptaPrivacidad\":true}", token(sesionRegistro));
        assertThat(rReg.statusCode()).isEqualTo(201);

        // Intento de inicio de sesión con contraseña en POST /api/auth/login
        Sesion sesionLogin = anonima();
        http(sesionLogin, "GET", "/api/auth/sesion", null, null);

        HttpResponse<String> rLogin = http(sesionLogin, "POST", "/api/auth/login",
                "{\"correo\":\"" + correo + "\",\"password\":\"CualquierClave123!\"}", token(sesionLogin));

        assertThat(rLogin.statusCode()).isEqualTo(401);
        JsonNode json = mapper.readTree(rLogin.body());
        assertThat(json.get("codigo").asText()).isEqualTo("CREDENCIALES_INVALIDAS");
        assertThat(json.get("detail").asText()).isEqualTo("No se pudo iniciar sesión con las credenciales indicadas.");
    }

    @Test
    void registro_sinAceptaPrivacidad_devuelve400() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", "sub-nopriv", "nopriv@ejemplo.test", "Sin Privacidad", null, null, exp));

        String cuerpo = "{\"telefono\":\"999111222\",\"aceptaPrivacidad\":false}";
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(400);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("VALIDACION");
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "99911122a", "", "999111222333"})
    void registro_telefonoInvalido_devuelve400(String telefonoInvalido) throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", "sub-tel-inv", "telinv@ejemplo.test", "Tel Invalido", null, null, exp));

        String cuerpo = "{\"telefono\":\"" + telefonoInvalido + "\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(400);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("VALIDACION");
    }

    @Test
    void registro_pendienteReutilizado_devuelve404() throws Exception {
        String correo = "cliente.unsolo.uso@ejemplo.test";
        String sub = "sub-unsolo-uso";

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", sub, correo, "Un Solo Uso", null, null, exp));

        String cuerpo = "{\"telefono\":\"999333444\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> r1 = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));
        assertThat(r1.statusCode()).isEqualTo(201);

        // La respuesta borró la cookie de la sesión mediante Max-Age=0
        // Una segunda petición sin la cookie pendiente da 404
        HttpResponse<String> r2 = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));
        assertThat(r2.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r2.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
    }

    @Test
    void dosRegistrosConMismoSub_dejanUnaSolaCuenta() throws Exception {
        String subCompartido = "sub-duplicado-carrera";

        // Primer registro con éxito
        Sesion sesion1 = anonima();
        http(sesion1, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion1, new PendienteGoogleEstado(
                "REGISTRO", subCompartido, "usuario.uno@ejemplo.test", "Uno", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> r1 = http(sesion1, "POST", "/api/n/a/registro/google",
                "{\"telefono\":\"999444555\",\"aceptaPrivacidad\":true}", token(sesion1));
        assertThat(r1.statusCode()).isEqualTo(201);

        // Segundo registro con el mismo sujeto de Google en otra sesión
        Sesion sesion2 = anonima();
        http(sesion2, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion2, new PendienteGoogleEstado(
                "REGISTRO", subCompartido, "usuario.dos@ejemplo.test", "Dos", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> r2 = http(sesion2, "POST", "/api/n/a/registro/google",
                "{\"telefono\":\"999555666\",\"aceptaPrivacidad\":true}", token(sesion2));

        assertThat(r2.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(r2.body());
        assertThat(json.get("codigo").asText()).isEqualTo("IDENTIDAD_YA_VINCULADA");

        // Solo queda una cuenta y una identidad vinculada a ese sujeto
        long identidadesConSub = jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                Long.class, subCompartido);
        assertThat(identidadesConSub).isEqualTo(1L);
    }

    @Test
    void registro_subYCorreoNoAparecenEnLosLogs() throws Exception {
        String correoSensible = "sensible.oculto@ejemplo.test";
        String subSensible = "sub-secreto-no-logueable-99999";

        Logger authLogger = (Logger) LoggerFactory.getLogger(GoogleAuthService.class);
        Logger controllerLogger = (Logger) LoggerFactory.getLogger(RegistroNegocioGoogleController.class);

        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        authLogger.addAppender(appender);
        controllerLogger.addAppender(appender);

        try {
            Sesion sesion = anonima();
            http(sesion, "GET", "/api/auth/sesion", null, null);

            long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
            fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                    "REGISTRO", subSensible, correoSensible, "Cliente Privado", null, null, exp));

            HttpResponse<String> r = http(sesion, "POST", "/api/n/a/registro/google",
                    "{\"telefono\":\"999666777\",\"aceptaPrivacidad\":true}", token(sesion));
            assertThat(r.statusCode()).isEqualTo(201);

            // Comprobar que ningún mensaje registrado contiene el sujeto ni el correo sensible
            assertThat(appender.list)
                    .extracting(ILoggingEvent::getFormattedMessage)
                    .noneMatch(mensaje -> mensaje.contains(subSensible) || mensaje.contains(correoSensible));
        } finally {
            authLogger.detachAppender(appender);
            controllerLogger.detachAppender(appender);
            appender.stop();
        }
    }
}
