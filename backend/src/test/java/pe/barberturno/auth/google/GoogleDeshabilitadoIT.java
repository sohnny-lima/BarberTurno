package pe.barberturno.auth.google;

import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.users.Usuario;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración para el comportamiento cuando Google OAuth2 está deshabilitado por defecto (V2-DA-126).
 * Verifica que /api/auth/proveedores devuelva google:false, que las rutas técnicas OAuth2 respondan 401 sin
 * reenvío a la SPA (incluso con Accept text/html), y que la autenticación tradicional con contraseña funcione normalmente.
 * Con Google deshabilitado y cookies firmadas válidas emitidas a mano, todos los endpoints salvo /proveedores
 * responden 404 sin consumir cookies ni crear usuarios, identidades ni sesiones.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.1
 */
@TestPropertySource(properties = {
        "barberturno.google.habilitado=false"
})
class GoogleDeshabilitadoIT extends GoogleAuthPruebaBase {

    @Test
    void proveedores_conConfiguracionPorDefecto_devuelveGoogleFalse() throws Exception {
        Sesion sesion = anonima();
        HttpResponse<String> respuesta = http(sesion, "GET", "/api/auth/proveedores", null, null);

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.has("google")).isTrue();
        assertThat(json.get("google").asBoolean()).isFalse();
        // Sin SMTP ni buzón local (perfil test) no se ofrece la recuperación por correo.
        assertThat(json.get("recuperacionCorreo").asBoolean()).isFalse();
    }

    @Test
    void oauth2AuthorizationGoogle_sinGoogleHabilitado_devuelve401YNoReenviaASpa() throws Exception {
        Sesion sesion = anonima();
        // Con cabecera Accept: text/html para comprobar que SpaForwardFilter no lo trata como ruta Angular
        HttpResponse<String> respuesta = http(sesion, "GET", "/oauth2/authorization/google", null, null, "text/html");

        assertThat(respuesta.statusCode()).isEqualTo(401);
        assertThat(respuesta.headers().firstValue("Content-Type").orElse(""))
                .contains("application/problem+json");

        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_AUTENTICADO");
        assertThat(respuesta.body()).doesNotContain("<!DOCTYPE html>").doesNotContain("<html");
    }

    @Test
    void loginOAuth2CodeGoogle_sinGoogleHabilitado_devuelve401YNoReenviaASpa() throws Exception {
        Sesion sesion = anonima();
        HttpResponse<String> respuesta = http(sesion, "GET", "/login/oauth2/code/google?code=fake-code&state=fake-state",
                null, null, "text/html");

        assertThat(respuesta.statusCode()).isEqualTo(401);
        assertThat(respuesta.headers().firstValue("Content-Type").orElse(""))
                .contains("application/problem+json");

        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_AUTENTICADO");
        assertThat(respuesta.body()).doesNotContain("<!DOCTYPE html>").doesNotContain("<html");
    }

    @Test
    void loginConPassword_sigueFuncionandoNormalmente() throws Exception {
        Usuario usuario = cuenta("cliente-deshabilitado");

        // Autenticación tradicional mediante POST /api/auth/login
        Sesion sesion = login("cliente-deshabilitado");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());

        HttpResponse<String> respuestaSesion = http(sesion, "GET", "/api/auth/sesion", null, null);
        assertThat(respuestaSesion.statusCode()).isEqualTo(200);

        JsonNode json = mapper.readTree(respuestaSesion.body());
        assertThat(json.get("id").asLong()).isEqualTo(usuario.getId());
        assertThat(json.get("correo").asText()).isEqualTo(usuario.getCorreo());
        assertThat(json.get("nombre").asText()).isEqualTo(usuario.getNombre());
    }

    @Test
    void iniciarVinculacion_conGoogleDeshabilitado_devuelve404SinEmitirCookieInicio() throws Exception {
        Usuario usuario = cuenta("deshab-inicio");
        Sesion sesion = login("deshab-inicio");

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vinculacion", null, token(sesion));

        assertThat(r.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> CookiesGoogle.COOKIE_INICIO.equals(c.getName()));
    }

    @Test
    void pendiente_conGoogleDeshabilitado_devuelve404SinConsumir() throws Exception {
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", "sub-deshab-pend", "deshab.pend@ejemplo.test", "Nombre", null, null, exp));

        HttpResponse<String> r = http(sesion, "GET", "/api/auth/google/pendiente", null, null);

        assertThat(r.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
        // La cookie sigue presente y sin consumir
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
    }

    @Test
    void vincular_conGoogleDeshabilitado_devuelve404SinVincularNiEmitirSesion() throws Exception {
        Usuario usuario = cuenta("deshab-vincular");
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_CONTRASENA", "sub-deshab-vinc", usuario.getCorreo(), "Nombre", null, null, exp));

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular",
                "{\"password\":\"" + CLAVE + "\"}", token(sesion));

        assertThat(r.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));

        long identidadesVinculadas = jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto='sub-deshab-vinc'", Long.class);
        assertThat(identidadesVinculadas).isZero();
    }

    @Test
    void confirmarVinculacion_conGoogleDeshabilitado_devuelve404SinVincularNiModificar() throws Exception {
        Usuario usuario = cuenta("deshab-conf");
        Sesion sesion = login("deshab-conf");

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-deshab-conf", "deshab.conf@ejemplo.test", "Nombre",
                usuario.getId(), usuario.getTokenVersion(), exp));

        HttpResponse<String> r = http(sesion, "POST", "/api/auth/google/vincular/confirmar", null, token(sesion));

        assertThat(r.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");

        long identidadesVinculadas = jdbc.queryForObject(
                "SELECT count(*) FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto='sub-deshab-conf'", Long.class);
        assertThat(identidadesVinculadas).isZero();
    }

    @Test
    void registroGoogle_conGoogleDeshabilitado_devuelve404SinCrearCuentaNiFichaNiSesion() throws Exception {
        String correo = "deshab.reg@ejemplo.test";
        String sub = "sub-deshab-reg";
        Sesion sesion = anonima();
        http(sesion, "GET", "/api/auth/sesion", null, null);

        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        fijarCookiePendiente(sesion, new PendienteGoogleEstado(
                "REGISTRO", sub, correo, "Nombre Deshab", null, null, exp));

        long usuariosAntes = usuarios.count();
        long identidadesAntes = identidades.count();

        String cuerpo = "{\"telefono\":\"999111444\",\"aceptaPrivacidad\":true}";
        HttpResponse<String> r = http(sesion, "POST", "/api/n/a/registro/google", cuerpo, token(sesion));

        assertThat(r.statusCode()).isEqualTo(404);
        JsonNode json = mapper.readTree(r.body());
        assertThat(json.get("codigo").asText()).isEqualTo("NO_ENCONTRADO");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
        assertThat(usuarios.count()).isEqualTo(usuariosAntes);
        assertThat(identidades.count()).isEqualTo(identidadesAntes);
        assertThat(usuarios.findByCorreo(correo)).isEmpty();
    }
}
