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
        var identidad = jdbc.queryForMap(
                "select usuario_id, correo_proveedor from identidad_externa where proveedor='GOOGLE' and sujeto=?", sub);
        assertThat(((Number) identidad.get("usuario_id")).longValue()).isEqualTo(creado.getId());
        assertThat(identidad.get("correo_proveedor")).isEqualTo(correo);

        // Ficha local creada en el negocio 'a' de la ruta canónica
        long fichasEnA = contarFichas(a, creado.getId());
        assertThat(fichasEnA).isEqualTo(1L);

        // Garantía de aislamiento: NINGUNA ficha creada en el negocio 'b'
        long fichasEnB = contarFichas(b, creado.getId());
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
    void registro_pendienteReutilizado_devuelve409SinCrearCuentaNueva() throws Exception {
        String correo = "cliente.unsolo.uso@ejemplo.test";
        String sub = "sub-unsolo-uso";

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                "REGISTRO", sub, correo, "Un Solo Uso", null, null, exp);
        fijarCookiePendiente(sesion, pendiente);

        String cuerpo = "{\"telefono\":\"999333444\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> r1 = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));
        assertThat(r1.statusCode()).isEqualTo(201);

        long usuariosTrasPrimerRegistro = usuarios.count();
        long identidadesTrasPrimerRegistro = identidades.count();

        // Reenviar el valor de un pendiente ya usado responde 409 sin crear ni vincular nada
        fijarCookiePendiente(sesion, pendiente);
        HttpResponse<String> r2 = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));
        assertThat(r2.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(r2.body());
        assertThat(json.get("codigo").asText()).isIn("IDENTIDAD_YA_VINCULADA", "CORREO_DUPLICADO", "CONFLICTO");

        // Garantía: no se crea un segundo usuario ni una segunda identidad
        assertThat(usuarios.count()).isEqualTo(usuariosTrasPrimerRegistro);
        assertThat(identidades.count()).isEqualTo(identidadesTrasPrimerRegistro);
    }

    @Test
    void registro_sinCookiePendiente_devuelve404() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        String cuerpo = "{\"telefono\":\"999333555\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
    }

    @Test
    void registro_pendienteCaducado_devuelve404() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long expPasada = reloj.instant().minus(Duration.ofMinutes(1)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", "sub-caducado", "caducado@ejemplo.test", "Caducado", null, null, expPasada));

        String cuerpo = "{\"telefono\":\"999333666\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(respuesta.body());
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

    /**
     * Cuenta fichas activas dentro del ámbito RLS del negocio (sin él, cliente devuelve 0 filas).
     * @param negocio negocio cuyo ámbito se fija en la transacción
     * @param usuario cuenta cuyas fichas se cuentan
     * @return número de fichas activas de la cuenta en ese negocio
     */
    private long contarFichas(long negocio, long usuario) {
        return new org.springframework.transaction.support.TransactionTemplate(gestor).execute(tx -> {
            jdbc.queryForObject("select set_config('app.negocio_id', ?, true)", String.class, String.valueOf(negocio));
            return jdbc.queryForObject(
                    "select count(*) from cliente where negocio_id=? and usuario_id=? and activo=true",
                    Long.class, negocio, usuario);
        });
    }
}
