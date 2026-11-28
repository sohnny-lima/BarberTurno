package pe.barberturno.common.web;

import static pe.barberturno.support.RutasNegocioPruebas.negocio;

import java.util.List;
import java.util.Optional;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.users.Rol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc
class SpaForwardIT {
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"/", "/agenda", "/reservar", "/login", "/admin/usuarios", "/mis-citas"})
    void navegar_conHtml_reenviaAEntradaAngular(String ruta) throws Exception {
        mvc.perform(get(ruta).accept("text/html"))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }

    /** V2-DA-48: una cookie caducada o revocada no impide cargar la aplicación; la API la sigue rechazando. */
    @ParameterizedTest
    @ValueSource(strings = {"/", "/n/barberturno/agenda", "/negocios", "/ingresar"})
    void navegar_conCookieInvalida_sirveLaEntradaAngularYLaApiLaRechaza(String ruta) throws Exception {
        var cookie = new jakarta.servlet.http.Cookie("BT_SESION", "sesion-invalida-de-la-prueba");
        mvc.perform(get(ruta).accept("text/html").cookie(cookie))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/main-prueba.js").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/sesion").cookie(cookie)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        mvc.perform(get(negocio("/api/sesion")).cookie(cookie)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
    }

    @Test
    void navegar_conContextPath_conservaLaRutaDeReenvio() throws Exception {
        mvc.perform(get("/barberturno/agenda").contextPath("/barberturno").accept("text/html"))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "text/html;q=0", "valor-invalido"})
    void consultarRuta_sinAceptarHtml_noReenvia(String accept) throws Exception {
        mvc.perform(get("/agenda").header("Accept", accept))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @Test
    void consultarRuta_sinAccept_noReenvia() throws Exception {
        mvc.perform(get("/agenda"))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @Test
    void consultarArchivos_sirveHtmlYJavascriptSinReenvio() throws Exception {
        mvc.perform(get("/index.html").accept("text/html"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/html"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Entrada Angular de prueba")))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
        mvc.perform(get("/main-prueba.js").accept("text/html"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("console.log(")))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
        mvc.perform(head("/main-prueba.js")).andExpect(status().isOk());
        mvc.perform(get("/ausente.js").accept("text/html"))
                .andExpect(status().isNotFound())
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/n/barberturno/x", "/api", "/api/perfil", "/api/n/barberturno/reservas", "/api/n/barberturno/reservas/mias",
            "/api/n/barberturno/notificaciones", "/api/n/barberturno/usuarios", "/api/n/barberturno/reportes/resumen", "/actuator/env",
            "/v3/api-docs", "/swagger-ui", "/swagger-ui/index.html", "/oauth2/authorization/google", "/oauth2",
            "/login/oauth2/code/google", "/login/oauth2"})
    void consultarRutaProtegida_sinSesionConHtml_sigueCerrada(String ruta) throws Exception {
        mvc.perform(get(ruta).accept("text/html"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/%61ctuator/env", "/v3/%61pi-docs"})
    void consultarPrefijoCodificado_noEludeLaAutorizacion(String ruta) throws Exception {
        mvc.perform(get(URI.create(ruta)).accept("text/html"))
                .andExpect(status().isUnauthorized())
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/%61pi/perfil", "/%61pi/usuarios"})
    void consultarApiCodificada_rechazaPorDa36SinReenvioAngular(String ruta) throws Exception {
        mvc.perform(get(URI.create(ruta)).accept("text/html"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("VALIDACION"))
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/n/barberturno/usuarios", "/api/n/barberturno/reportes/resumen", "/api/n/barberturno/reservas"})
    @WithMockUser(roles = "CLIENTE")
    void consultarGestion_conClienteConHtml_conservaLaAutorizacion(String ruta) throws Exception {
        mvc.perform(get(ruta).accept("text/html")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "PATCH", "DELETE"})
    @WithMockUser(roles = "ADMIN")
    void escribirRutaAngular_conCsrfYAdmin_noAbreEscrituras(String metodo) throws Exception {
        // CSRF real (cookie + cabecera): el postprocesador csrf() sustituiría el repositorio del
        // contexto compartido por uno de sesión y rompería las clases que se ejecutan después.
        var xsrf = mvc.perform(get("/api/auth/sesion")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        mvc.perform(request(HttpMethod.valueOf(metodo), "/agenda").cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()).accept("text/html"))
                .andExpect(status().isForbidden())
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @Test
    void consultarHealth_sigueSiendoJsonSinDetalles() throws Exception {
        mvc.perform(get("/actuator/health").accept("application/json"))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().json("{\"status\":\"UP\"}"))
                .andExpect(result -> assertThat(result.getResponse().getForwardedUrl()).isNull());
    }

    @Test
    void cargarSpa_conPasswordTemporal_permitaCambiarPasswordSinAbrirApi() throws Exception {
        var usuario = new UsuarioAutenticado(1L, Rol.BARBERO, Optional.empty(), true);
        var auth = new UsernamePasswordAuthenticationToken(usuario, null,
                List.of(new SimpleGrantedAuthority("ROLE_BARBERO")));
        mvc.perform(get("/agenda").accept("text/html").with(authentication(auth)))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/main-prueba.js").with(authentication(auth))).andExpect(status().isOk());
        mvc.perform(get(negocio("/api/reservas")).with(authentication(auth)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_REQUERIDO"));
    }
}
