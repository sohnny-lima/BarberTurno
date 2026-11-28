package pe.barberturno.auth.google;

import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import pe.barberturno.users.Usuario;
import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración para el comportamiento cuando Google OAuth2 está deshabilitado por defecto (V2-DA-126).
 * Verifica que /api/auth/proveedores devuelva google:false, que las rutas técnicas OAuth2 respondan 401 sin
 * reenvío a la SPA (incluso con Accept text/html), y que la autenticación tradicional con contraseña funcione normalmente.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class GoogleDeshabilitadoIT extends GoogleAuthPruebaBase {

    @Test
    void proveedores_conConfiguracionPorDefecto_devuelveGoogleFalse() throws Exception {
        Sesion sesion = anonima();
        HttpResponse<String> respuesta = http(sesion, "GET", "/api/auth/proveedores", null, null);

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode json = mapper.readTree(respuesta.body());
        assertThat(json.has("google")).isTrue();
        assertThat(json.get("google").asBoolean()).isFalse();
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
}
