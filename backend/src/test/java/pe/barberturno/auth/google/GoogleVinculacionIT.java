package pe.barberturno.auth.google;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.customers.Cliente;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.users.Usuario;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración para los flujos de vinculación de cuentas con Google (Casos C y D, V2-DA-128).
 * Verifica comprobación de contraseñas por el mismo camino del login (RN-25), validación de CSRF,
 * aislamiento de administradores de plataforma, confirmación con sesión activa, control de tokenVersion,
 * prevención de cuentas o identidades duplicadas y preservación estricta de permisos, membresías y fichas.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class GoogleVinculacionIT extends GoogleAuthPruebaBase {

    // =========================================================================
    // CASO C: POST /api/auth/google/vincular {password}
    // =========================================================================

    @Test
    void vincular_sinCsrf_devuelve403SinEfectos() throws Exception {
        Usuario usuario = cuenta("c-sin-csrf");
        Sesion sesion = anonima();
        // Obtener cookie XSRF-TOKEN mediante lectura anónima
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long identidadesAntes = identidades.count();
        long usuariosAntes = usuarios.count();
        long fichasAntes = contarTotalFichas(a);

        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-sin-csrf", usuario.getCorreo(), "Nombre", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        // POST sin cabecera X-XSRF-TOKEN
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", null);

        assertThat(respuesta.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");

        assertThat(identidades.count()).isEqualTo(identidadesAntes);
        assertThat(usuarios.count()).isEqualTo(usuariosAntes);
        assertThat(contarTotalFichas(a)).isEqualTo(fichasAntes);
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void vincular_csrfIncorrecto_devuelve403SinEfectos() throws Exception {
        Usuario usuario = cuenta("c-csrf-inv");
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long identidadesAntes = identidades.count();
        long usuariosAntes = usuarios.count();
        long fichasAntes = contarTotalFichas(a);

        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-csrf-inv", usuario.getCorreo(), "Nombre", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", "csrf-incorrecto-falso");

        assertThat(respuesta.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");

        assertThat(identidades.count()).isEqualTo(identidadesAntes);
        assertThat(usuarios.count()).isEqualTo(usuariosAntes);
        assertThat(contarTotalFichas(a)).isEqualTo(fichasAntes);
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void vincular_conSesionIniciada_sinCsrf_devuelve403SinEfectosNiConsumirPendiente() throws Exception {
        Usuario usuarioSesion = cuenta("c-sesion-sincsrf");
        Sesion sesion = login("c-sesion-sincsrf");

        long identidadesAntes = identidades.count();
        long usuariosAntes = usuarios.count();
        long fichasAntes = contarTotalFichas(a);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-sesion-sincsrf", usuarioSesion.getCorreo(), "Nombre C Sin CSRF", null, null, exp));

        // POST sin cabecera X-XSRF-TOKEN
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", null);

        assertThat(respuesta.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");

        assertThat(identidades.count()).isEqualTo(identidadesAntes);
        assertThat(usuarios.count()).isEqualTo(usuariosAntes);
        assertThat(contarTotalFichas(a)).isEqualTo(fichasAntes);

        // No consume el pendiente en la sesión ni en la respuesta
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(respuesta.headers().allValues("Set-Cookie"))
                .noneMatch(h -> h.contains(CookiesGoogle.COOKIE_PENDIENTE + "="));

        // Conserva la sesión activa existente
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());
    }

    @Test
    void vincular_conSesionIniciada_csrfIncorrecto_devuelve403SinEfectosNiConsumirPendiente() throws Exception {
        Usuario usuarioSesion = cuenta("c-sesion-csrfinv");
        Sesion sesion = login("c-sesion-csrfinv");

        long identidadesAntes = identidades.count();
        long usuariosAntes = usuarios.count();
        long fichasAntes = contarTotalFichas(a);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-sesion-csrfinv", usuarioSesion.getCorreo(), "Nombre C CSRF Invalido", null, null, exp));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", "csrf-incorrecto-falso");

        assertThat(respuesta.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");

        assertThat(identidades.count()).isEqualTo(identidadesAntes);
        assertThat(usuarios.count()).isEqualTo(usuariosAntes);
        assertThat(contarTotalFichas(a)).isEqualTo(fichasAntes);

        // No consume el pendiente en la sesión ni en la respuesta
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(respuesta.headers().allValues("Set-Cookie"))
                .noneMatch(h -> h.contains(CookiesGoogle.COOKIE_PENDIENTE + "="));

        // Conserva la sesión activa existente
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());
    }

    @Test
    void vincular_sinPendiente_devuelve404() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
    }

    @Test
    void vincular_pendienteManipulado_devuelve404() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        // Fijar cookie con firma manipulada
        var cookie = new java.net.HttpCookie(CookiesGoogle.COOKIE_PENDIENTE, "payload-falso.firma-invalida");
        cookie.setPath("/");
        sesion.cookies().getCookieStore().add(java.net.URI.create("http://127.0.0.1:" + puerto), cookie);

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
    }

    @Test
    void vincular_passwordIncorrecta_cuentaIntentosYBloqueaAlQuinto() throws Exception {
        Usuario usuario = cuenta("c-bloqueo");
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        for (int intento = 1; intento <= 4; intento++) {
            fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                    "VINCULAR_CONTRASENA", "sub-c-bloqueo", usuario.getCorreo(), "Nombre", null, null, exp));

            HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular",
                    "{\"password\":\"ClaveErronea123\"}", token(sesion));

            assertThat(r.statusCode()).isEqualTo(401);
            JsonNode json = mapper.readTree(r.body());
            assertThat(json.get("codigo").asText()).isEqualTo("CREDENCIALES_INVALIDAS");

            Usuario enBd = usuarios.findById(usuario.getId()).orElseThrow();
            assertThat(enBd.getIntentosFallidos()).isEqualTo((short) intento);
            assertThat(enBd.getBloqueadoHasta()).isNull();
        }

        // Quinto intento fallido: activa el bloqueo temporal RN-25 por 15 minutos
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-bloqueo", usuario.getCorreo(), "Nombre", null, null, exp));

        HttpResponse<String> quinto = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"ClaveErronea123\"}", token(sesion));

        assertThat(quinto.statusCode()).isEqualTo(401);
        JsonNode jsonQuinto = mapper.readTree(quinto.body());
        assertThat(jsonQuinto.get("codigo").asText()).isEqualTo("CUENTA_BLOQUEADA_TEMPORALMENTE");

        Usuario bloqueado = usuarios.findById(usuario.getId()).orElseThrow();
        assertThat(bloqueado.getIntentosFallidos()).isEqualTo((short) 5);
        assertThat(bloqueado.getBloqueadoHasta()).isEqualTo(reloj.instant().plus(Duration.ofMinutes(15)));
    }

    @Test
    void vincular_passwordCorrecta_vinculaAuditaEIniciaSesion() throws Exception {
        Usuario usuario = cuenta("c-valido");
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-valido-1", usuario.getCorreo(), "Nombre C", null, null, exp));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("id").asLong()).isEqualTo(usuario.getId());
        assertThat(json.get("correo").asText()).isEqualTo(usuario.getCorreo());

        // Inicia sesión: BT_SESION y XSRF-TOKEN emitidos
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());

        // Identidad federada vinculada en la base de datos
        List<Map<String, Object>> identidadesList = jdbc.queryForList(
                "SELECT usuario_id, correo_proveedor FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                "sub-c-valido-1");
        assertThat(identidadesList).hasSize(1);
        assertThat(((Number) identidadesList.getFirst().get("usuario_id")).longValue()).isEqualTo(usuario.getId());
        assertThat(identidadesList.getFirst().get("correo_proveedor")).isEqualTo(usuario.getCorreo());

        // Acción VINCULAR_GOOGLE registrada en auditoria_plataforma
        long auditoriasVinculacion = jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_plataforma WHERE actor_id=? AND accion='VINCULAR_GOOGLE' AND objetivo_id=? AND negocio_id IS NULL",
                Long.class, usuario.getId(), usuario.getId());
        assertThat(auditoriasVinculacion).isEqualTo(1L);
    }

    @Test
    void vincular_passwordIncorrectaYSegundoIntentoCorrecto_vinculaYNoConsumePendienteEnElFallo() throws Exception {
        Usuario usuario = cuenta("c-reintento");
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-c-reintento", usuario.getCorreo(), "Nombre C", null, null, exp));

        // Primer intento con contraseña incorrecta
        HttpResponse<String> r1 = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"ClaveErronea123\"}", token(sesion));
        assertThat(r1.statusCode()).isEqualTo(401);
        JsonNode json1 = mapper.readTree(r1.body());
        assertThat(json1.get("codigo").asText()).isEqualTo("CREDENCIALES_INVALIDAS");

        // El pendiente NO se consumió: la cookie sigue vigente en la sesión
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto='sub-c-reintento'",
                Long.class)).isZero();

        // Avanzar el reloj dentro del plazo de 10 minutos (1 minuto)
        reloj.adelantar(Duration.ofMinutes(1));

        // Segundo intento con la contraseña correcta reutilizando el mismo pendiente
        HttpResponse<String> r2 = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));
        assertThat(r2.statusCode()).isEqualTo(200);
        JsonNode json2 = mapper.readTree(r2.body());
        assertThat(json2.get("id").asLong()).isEqualTo(usuario.getId());

        // Emitió sesión y vinculó en la base de datos
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto='sub-c-reintento'",
                Long.class)).isEqualTo(1L);
    }

    @Test
    void vincular_adminPlataforma_devuelve403() throws Exception {
        Usuario adminPlat = cuenta("c-adminplat");
        adminPlat.habilitarAdministracionPlataforma();
        usuarios.saveAndFlush(adminPlat);

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-adminplat", adminPlat.getCorreo(), "Admin", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
    }

    @Test
    void vincular_cuentaYaTieneGoogle_devuelve409IdentidadYaVinculada() throws Exception {
        Usuario usuario = cuenta("c-ya-vinculado");
        identidades.saveAndFlush(new IdentidadExterna(
                usuario, "GOOGLE", "sub-existente-1", usuario.getCorreo(), reloj.instant()));

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-nuevo-distinto", usuario.getCorreo(), "Nombre", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("IDENTIDAD_YA_VINCULADA");
    }

    @Test
    void vincular_subYaVinculadoEnOtraCuenta_devuelve409IdentidadYaVinculada() throws Exception {
        Usuario usuario1 = cuenta("c-sub-otra-1");
        Usuario usuario2 = cuenta("c-sub-otra-2");

        identidades.saveAndFlush(new IdentidadExterna(
                usuario1, "GOOGLE", "sub-compartido", usuario1.getCorreo(), reloj.instant()));

        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-compartido", usuario2.getCorreo(), "Nombre", null, null,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("IDENTIDAD_YA_VINCULADA");
    }

    // =========================================================================
    // CASO D: POST /api/auth/google/vinculacion y POST /api/auth/google/vincular/confirmar
    // =========================================================================

    @Test
    void iniciarVinculacion_sinSesion_devuelve401() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vinculacion", null, token(sesion));
        assertThat(r.statusCode()).isEqualTo(401);
    }

    @Test
    void iniciarVinculacion_sinCsrf_devuelve403SinEfectos() throws Exception {
        cuenta("d-sin-csrf");
        Sesion sesion = login("d-sin-csrf");

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vinculacion", null, null);
        assertThat(r.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> CookiesGoogle.COOKIE_INICIO.equals(c.getName()));
    }

    @Test
    void iniciarVinculacion_csrfIncorrecto_devuelve403SinEfectos() throws Exception {
        cuenta("d-csrf-inv");
        Sesion sesion = login("d-csrf-inv");

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vinculacion", null, "csrf-incorrecto-falso");
        assertThat(r.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> CookiesGoogle.COOKIE_INICIO.equals(c.getName()));
    }

    @Test
    void iniciarVinculacion_adminPlataforma_devuelve403() throws Exception {
        HttpResponse<String> r = http(admin, "POST", "/api/auth/google/vinculacion", null, token(admin));
        assertThat(r.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
    }

    @Test
    void iniciarVinculacion_conSesionValida_emiteCookieInicioYDevuelveUrl() throws Exception {
        Usuario usuario = cuenta("d-inicio-valido");
        Sesion sesion = login("d-inicio-valido");

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vinculacion", null, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("url").asText()).isEqualTo("/oauth2/authorization/google?returnUrl=/perfil");

        // Verifica que la cookie BT_GOOGLE_INICIO fue emitida
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_INICIO.equals(c.getName()) && !c.getValue().isBlank());
    }

    @Test
    void confirmar_sinSesion_devuelve401() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular/confirmar", null, token(sesion));
        assertThat(r.statusCode()).isEqualTo(401);
    }

    @Test
    void confirmar_sinCsrf_devuelve403SinEfectos() throws Exception {
        Usuario usuario = cuenta("d-conf-sin-csrf");
        Sesion sesion = login("d-conf-sin-csrf");
        long identidadesAntes = identidades.count();

        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-sin-csrf", "correo@ejemplo.test", "Nombre",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular/confirmar", null, null);
        assertThat(r.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
        assertThat(identidades.count()).isEqualTo(identidadesAntes);
    }

    @Test
    void confirmar_csrfIncorrecto_devuelve403SinEfectos() throws Exception {
        Usuario usuario = cuenta("d-conf-csrf-inv");
        Sesion sesion = login("d-conf-csrf-inv");
        long identidadesAntes = identidades.count();

        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-csrf-inv", "correo@ejemplo.test", "Nombre",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular/confirmar", null, "csrf-incorrecto-falso");
        assertThat(r.statusCode()).isEqualTo(403);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("PROHIBIDO");
        assertThat(identidades.count()).isEqualTo(identidadesAntes);
    }

    @Test
    void confirmar_conOtraCuenta_devuelve409SinVincular() throws Exception {
        Usuario usuarioA = cuenta("d-otro-a");
        Usuario usuarioB = cuenta("d-otro-b");

        // Sesión iniciada con usuario B
        Sesion sesionB = login("d-otro-b");

        // Pero la cookie pendiente porta usuarioId de usuario A
        fijarCookiePendiente(sesionB, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-otro", "correo@ejemplo.test", "Nombre",
                usuarioA.getId(), usuarioA.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesionB, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesionB));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("CONFLICTO");

        // Garantía: no se vinculó ninguna cuenta
        long vinculados = jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                Long.class, "sub-d-otro");
        assertThat(vinculados).isZero();
    }

    @Test
    void confirmar_conTokenVersionCambiada_devuelve409() throws Exception {
        Usuario usuario = cuenta("d-tv-cambiada");
        Sesion sesion = login("d-tv-cambiada");

        // Estado pendiente con tokenVersion inicial (0)
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-tv", "correo@ejemplo.test", "Nombre",
                usuario.getId(), 0,
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        // Cambio de contraseña para incrementar tokenVersion en la base de datos
        http(sesion, "PUT", "/api/auth/password",
                "{\"passwordActual\":\"" + CLAVE + "\",\"passwordNueva\":\"NuevaClave123!\"}", token(sesion));

        Usuario actualizado = usuarios.findById(usuario.getId()).orElseThrow();
        assertThat(actualizado.getTokenVersion()).isEqualTo(1);

        // Confirmación con la cookie que porta tokenVersion=0
        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("CONFLICTO");
    }

    @Test
    void confirmar_subYaVinculadoEnOtraCuenta_devuelve409IdentidadYaVinculada() throws Exception {
        Usuario usuario1 = cuenta("d-sub-otra-1");
        Usuario usuario2 = cuenta("d-sub-otra-2");

        identidades.saveAndFlush(new IdentidadExterna(
                usuario1, "GOOGLE", "sub-d-colision", usuario1.getCorreo(), reloj.instant()));

        Sesion sesion2 = login("d-sub-otra-2");
        fijarCookiePendiente(sesion2, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-colision", "nuevo-google@ejemplo.test", "Nombre",
                usuario2.getId(), usuario2.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion2, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesion2));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("IDENTIDAD_YA_VINCULADA");
        // No revela a qué cuenta pertenecía
        assertThat(respuesta.body()).doesNotContain("d-sub-otra-1");
    }

    @Test
    void confirmar_cuentaYaTieneGoogle_devuelve409Conflicto() throws Exception {
        Usuario usuario = cuenta("d-ya-tiene");
        identidades.saveAndFlush(new IdentidadExterna(
                usuario, "GOOGLE", "sub-original", usuario.getCorreo(), reloj.instant()));

        Sesion sesion = login("d-ya-tiene");
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-nuevo-segundo", "segundo@ejemplo.test", "Nombre",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(409);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("CONFLICTO");
    }

    @Test
    void confirmar_valida_vinculaYAudita() throws Exception {
        Usuario usuario = cuenta("d-valido");
        Sesion sesion = login("d-valido");

        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-exito", "google.d@ejemplo.test", "Nombre D",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("id").asLong()).isEqualTo(usuario.getId());

        List<Map<String, Object>> identidadesList = jdbc.queryForList(
                "SELECT usuario_id, correo_proveedor FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                "sub-d-exito");
        assertThat(identidadesList).hasSize(1);
        assertThat(((Number) identidadesList.getFirst().get("usuario_id")).longValue()).isEqualTo(usuario.getId());
        assertThat(identidadesList.getFirst().get("correo_proveedor")).isEqualTo("google.d@ejemplo.test");

        long auditorias = jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_plataforma WHERE actor_id=? AND accion='VINCULAR_GOOGLE' AND objetivo_id=?",
                Long.class, usuario.getId(), usuario.getId());
        assertThat(auditorias).isEqualTo(1L);
    }

    @Test
    void permisosNoCambian_membresiasYFichasSiguenIgualTrasVincular() throws Exception {
        Usuario usuario = cuenta("permisos-intactos");

        // Crear una membresía de BARBERO en negocio 'a' y una ficha local en 'a' bajo su contexto
        membresias.save(new Membresia(a, usuario.getId(), RolNegocio.BARBERO, reloj.instant()));
        new TransactionTemplate(gestor).executeWithoutResult(status -> {
            jdbc.execute("SELECT set_config('app.negocio_id', '" + a + "', true)");
            clientes.saveAndFlush(new Cliente(usuario, reloj.instant()));
        });

        List<Map<String, Object>> membresiasPrevias = jdbc.queryForList(
                "SELECT negocio_id, rol, estado FROM membresia WHERE usuario_id=? ORDER BY id", usuario.getId());
        List<Map<String, Object>> clientesPrevios = new TransactionTemplate(gestor).execute(status -> {
            jdbc.execute("SELECT set_config('app.negocio_id', '" + a + "', true)");
            return jdbc.queryForList(
                    "SELECT negocio_id, activo, nombre FROM cliente WHERE usuario_id=? ORDER BY id", usuario.getId());
        });

        assertThat(membresiasPrevias).hasSize(1);
        assertThat(clientesPrevios).hasSize(1);

        // Ejecutar vinculación confirmada Caso D
        Sesion sesion = login("permisos-intactos");
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-permisos-d", "google-perm@ejemplo.test", "Nombre",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular/confirmar", null, token(sesion));
        assertThat(r.statusCode()).isEqualTo(200);

        // Las membresías y fichas se mantienen exactamente iguales
        List<Map<String, Object>> membresiasPosteriores = jdbc.queryForList(
                "SELECT negocio_id, rol, estado FROM membresia WHERE usuario_id=? ORDER BY id", usuario.getId());
        List<Map<String, Object>> clientesPosteriores = new TransactionTemplate(gestor).execute(status -> {
            jdbc.execute("SELECT set_config('app.negocio_id', '" + a + "', true)");
            return jdbc.queryForList(
                    "SELECT negocio_id, activo, nombre FROM cliente WHERE usuario_id=? ORDER BY id", usuario.getId());
        });

        assertThat(membresiasPosteriores).isEqualTo(membresiasPrevias);
        assertThat(clientesPosteriores).isEqualTo(clientesPrevios);
    }

    @Test
    void confirmar_conIdMayorA127_vinculaAuditaYConservaSesion() throws Exception {
        // Avanza la secuencia de usuario para que el id supere 127 (evita desbordamientos de tipos de 8 bits)
        // setval exige UPDATE sobre la secuencia (el rol de la aplicación no lo tiene); nextval solo USAGE.
        jdbc.queryForObject("SELECT max(v) FROM (SELECT nextval(pg_get_serial_sequence('usuario', 'id')) v "
                + "FROM generate_series(1, 200)) s", Long.class);

        Usuario usuario = cuenta("d-id-alto");
        assertThat(usuario.getId()).isGreaterThan(127L);

        Sesion sesion = login("d-id-alto");
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d-id-alto", "alto@ejemplo.test", "Nombre Alto",
                usuario.getId(), usuario.getTokenVersion(),
                reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond()));

        HttpResponse<String> respuesta = http(sesion, "POST", "/api/auth/google/vincular/confirmar",
                null, token(sesion));

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("id").asLong()).isEqualTo(usuario.getId());

        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT usuario_id, correo_proveedor FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                "sub-d-id-alto");
        assertThat(filas).hasSize(1);
        assertThat(((Number) filas.getFirst().get("usuario_id")).longValue()).isEqualTo(usuario.getId());

        long auditorias = jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_plataforma WHERE actor_id=? AND accion='VINCULAR_GOOGLE' AND objetivo_id=?",
                Long.class, usuario.getId(), usuario.getId());
        assertThat(auditorias).isEqualTo(1L);
    }

    /**
     * Cuenta fichas de cliente en el negocio dentro de una transacción con ámbito RLS fijado.
     * @param negocio identificador del negocio
     * @return total de registros en la tabla cliente para ese negocio
     */
    private long contarTotalFichas(long negocio) {
        return new TransactionTemplate(gestor).execute(status -> {
            jdbc.queryForObject("select set_config('app.negocio_id', ?, true)", String.class, String.valueOf(negocio));
            return jdbc.queryForObject("select count(*) from cliente where negocio_id=?", Long.class, negocio);
        });
    }
}
