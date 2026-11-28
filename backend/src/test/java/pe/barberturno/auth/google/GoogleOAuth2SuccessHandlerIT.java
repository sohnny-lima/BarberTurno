package pe.barberturno.auth.google;

import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.annotation.DirtiesContext;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.IdentidadExternaRepository;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración para GoogleOAuth2SuccessHandler (V2-DA-128).
 * Comprueba los casos A, B, C y D, cuentas inactivas y administradores de plataforma,
 * preservación de returnUrl y la garantía de que el callback nunca crea cuentas ni vincula por sí solo.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@SpringBootTest(properties = {
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        "barberturno.admin.correo=", "barberturno.admin.password=", "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false",
        "barberturno.google.habilitado=true",
        "barberturno.google.client-id=fake-client-id",
        "barberturno.google.client-secret=fake-client-secret"})
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class GoogleOAuth2SuccessHandlerIT {

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private GoogleOAuth2SuccessHandler handler;

    @Autowired
    private UsuarioRepository usuarios;

    @Autowired
    private IdentidadExternaRepository identidades;

    @Autowired
    private CookiesGoogle cookies;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private RelojAjustable reloj;

    @Autowired
    private JdbcNegocioPruebas sql;

    @BeforeEach
    void preparar() {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
    }

    @AfterEach
    void limpiar() {
        LimpiezaBaseDatos.limpiar(sql);
    }

    @Test
    void casoA_subVinculadoCuentaActiva_emiteSesionActualizaUltimoUsoYRedirigeOk() throws IOException {
        Usuario usuario = usuarios.saveAndFlush(new Usuario(
                "Cliente Caso A", "caso-a@ejemplo.test", "999111001",
                passwords.encode("ClaveA123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        Instant pasado = reloj.instant().minus(Duration.ofHours(2));
        IdentidadExterna identidad = identidades.saveAndFlush(new IdentidadExterna(
                usuario, "GOOGLE", "sub-caso-a-1", "caso-a@ejemplo.test", pasado));

        long usuariosIniciales = usuarios.count();
        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, "/n/sur/reservar?papel=cliente", "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-caso-a-1", "caso-a@ejemplo.test", true, "Cliente Caso A");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("/acceso/google?resultado=ok&returnUrl=%2Fn%2Fsur%2Freservar%3Fpapel%3Dcliente");

        // Emite BT_SESION y XSRF-TOKEN
        List<String> setCookies = response.getHeaders("Set-Cookie");
        assertThat(setCookies).anyMatch(c -> c.startsWith("BT_SESION="));
        assertThat(setCookies).anyMatch(c -> c.startsWith("XSRF-TOKEN="));

        // Actualiza ultimo_uso_en en la base de datos
        IdentidadExterna actualizada = identidades.findById(identidad.getId()).orElseThrow();
        assertThat(actualizada.getUltimoUsoEn()).isEqualTo(reloj.instant());

        // Garantía: no crea cuentas ni identidades nuevas
        assertThat(usuarios.count()).isEqualTo(usuariosIniciales);
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    @Test
    void casoA_cuentaInactiva_redirigeErrorSinSesion() throws IOException {
        Usuario inactivo = new Usuario("Inactivo", "inactivo@ejemplo.test", "999111002",
                passwords.encode("ClaveA123"), Rol.CLIENTE, reloj.instant(), reloj.instant());
        inactivo.desactivar(reloj.instant());
        usuarios.saveAndFlush(inactivo);

        identidades.saveAndFlush(new IdentidadExterna(
                inactivo, "GOOGLE", "sub-inactivo", "inactivo@ejemplo.test", reloj.instant()));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, auth("sub-inactivo", "inactivo@ejemplo.test", true, "Inactivo"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
    }

    @Test
    void casoA_adminPlataforma_redirigeErrorSinSesion() throws IOException {
        Usuario adminPlat = new Usuario("Admin Plataforma", "adminplat@ejemplo.test", null,
                passwords.encode("ClaveA123"), Rol.ADMIN, null, reloj.instant());
        adminPlat.habilitarAdministracionPlataforma();
        usuarios.saveAndFlush(adminPlat);

        identidades.saveAndFlush(new IdentidadExterna(
                adminPlat, "GOOGLE", "sub-admin-plat", "adminplat@ejemplo.test", reloj.instant()));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, auth("sub-admin-plat", "adminplat@ejemplo.test", true, "Admin"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
    }

    @Test
    void casoB_subNuevoSinCuenta_emitePendienteRegistroRedirigeCompletarYNoCreaUsuario() throws IOException {
        long usuariosIniciales = usuarios.count();
        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, "/n/sur/reservar", "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-nuevo-b", "nuevo-b@ejemplo.test", true, "Nuevo Cliente");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("/acceso/google?resultado=completar&returnUrl=%2Fn%2Fsur%2Freservar");

        // Emite cookie BT_GOOGLE_PENDIENTE, nunca BT_SESION
        List<String> setCookies = response.getHeaders("Set-Cookie");
        assertThat(setCookies).noneMatch(c -> c.startsWith("BT_SESION="));
        String setCookiePendiente = setCookies.stream()
                .filter(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="))
                .findFirst().orElseThrow();

        String valorCookie = extraerValorCookie(setCookiePendiente, CookiesGoogle.COOKIE_PENDIENTE);
        MockHttpServletRequest reqLectura = new MockHttpServletRequest();
        reqLectura.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, valorCookie));

        PendienteGoogleEstado pendiente = cookies.leerPendiente(reqLectura);
        assertThat(pendiente).isNotNull();
        assertThat(pendiente.tipo()).isEqualTo("REGISTRO");
        assertThat(pendiente.sub()).isEqualTo("sub-nuevo-b");
        assertThat(pendiente.correo()).isEqualTo("nuevo-b@ejemplo.test");
        assertThat(pendiente.nombre()).isEqualTo("Nuevo Cliente");
        assertThat(pendiente.usuarioId()).isNull();

        // Garantía: no se crea usuario ni identidad en la BD durante el callback
        assertThat(usuarios.count()).isEqualTo(usuariosIniciales);
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
        assertThat(usuarios.findByCorreo("nuevo-b@ejemplo.test")).isEmpty();
    }

    @Test
    void casoB_sinEmailVerified_redirigeErrorSinPendienteNiCuenta() throws IOException {
        long usuariosIniciales = usuarios.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-no-verif", "noverif@ejemplo.test", false, "No Verificado");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).startsWith("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="));
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
        assertThat(usuarios.count()).isEqualTo(usuariosIniciales);
    }

    @Test
    void casoC_subNuevoConCuentaMismoCorreo_emitePendienteVincularContrasenaYNoVincula() throws IOException {
        Usuario existente = usuarios.saveAndFlush(new Usuario(
                "Usuario Existente", "existente-c@ejemplo.test", "999111003",
                passwords.encode("ClaveExistente123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, "/perfil", "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-c-nuevo", "existente-c@ejemplo.test", true, "Google Name");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("/acceso/google?resultado=vincular&returnUrl=%2Fperfil");

        List<String> setCookies = response.getHeaders("Set-Cookie");
        assertThat(setCookies).noneMatch(c -> c.startsWith("BT_SESION="));
        String setCookiePendiente = setCookies.stream()
                .filter(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="))
                .findFirst().orElseThrow();

        String valorCookie = extraerValorCookie(setCookiePendiente, CookiesGoogle.COOKIE_PENDIENTE);
        MockHttpServletRequest reqLectura = new MockHttpServletRequest();
        reqLectura.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, valorCookie));

        PendienteGoogleEstado pendiente = cookies.leerPendiente(reqLectura);
        assertThat(pendiente).isNotNull();
        assertThat(pendiente.tipo()).isEqualTo("VINCULAR_CONTRASENA");
        assertThat(pendiente.sub()).isEqualTo("sub-c-nuevo");
        assertThat(pendiente.correo()).isEqualTo("existente-c@ejemplo.test");

        // Garantía: NUNCA se vincula solo porque coincida el correo
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
        assertThat(jdbc.queryForObject(
                "select count(*) from identidad_externa where usuario_id=? and proveedor='GOOGLE'",
                Long.class, existente.getId())).isZero();
    }

    @Test
    void casoC_sinEmailVerified_redirigeErrorSinVincular() throws IOException {
        usuarios.saveAndFlush(new Usuario(
                "Usuario Existente", "existente-sin-verif@ejemplo.test", "999111004",
                passwords.encode("Clave123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-sin-verif", "existente-sin-verif@ejemplo.test", false, "Name");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).isEqualTo("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="));
    }

    @Test
    void casoC_cuentaAdminPlataforma_redirigeErrorSinPendienteNiVinculo() throws IOException {
        Usuario adminPlat = new Usuario("Admin Plataforma", "admin-plat-c@ejemplo.test", null,
                passwords.encode("Clave123"), Rol.ADMIN, null, reloj.instant());
        adminPlat.habilitarAdministracionPlataforma();
        usuarios.saveAndFlush(adminPlat);

        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-c-adminplat", "admin-plat-c@ejemplo.test", true, "Admin Plat");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).isEqualTo("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="));
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    @Test
    void casoC_cuentaInactiva_redirigeErrorSinPendienteNiVinculo() throws IOException {
        Usuario inactivo = new Usuario("Inactivo C", "inactivo-c@ejemplo.test", "999111999",
                passwords.encode("Clave123"), Rol.CLIENTE, reloj.instant(), reloj.instant());
        inactivo.desactivar(reloj.instant());
        usuarios.saveAndFlush(inactivo);

        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, null, "ENTRAR", null, null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-c-inactivo", "inactivo-c@ejemplo.test", true, "Inactivo");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).isEqualTo("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="));
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    @Test
    void casoD_propositoVincularConSesion_emitePendienteVincularSesionYNoVincula() throws IOException {
        Usuario usuario = usuarios.saveAndFlush(new Usuario(
                "Usuario Sesion", "sesion-d@ejemplo.test", "999111005",
                passwords.encode("ClaveD123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, "/perfil", "VINCULAR", usuario.getId(), usuario.getTokenVersion());
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-google-d", "google-d@ejemplo.test", true, "Google Usuario");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl())
                .isEqualTo("/acceso/google?resultado=confirmar-vinculo&returnUrl=%2Fperfil");

        List<String> setCookies = response.getHeaders("Set-Cookie");
        assertThat(setCookies).noneMatch(c -> c.startsWith("BT_SESION="));

        String setCookiePendiente = setCookies.stream()
                .filter(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="))
                .findFirst().orElseThrow();

        String valorCookie = extraerValorCookie(setCookiePendiente, CookiesGoogle.COOKIE_PENDIENTE);
        MockHttpServletRequest reqLectura = new MockHttpServletRequest();
        reqLectura.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, valorCookie));

        PendienteGoogleEstado pendiente = cookies.leerPendiente(reqLectura);
        assertThat(pendiente).isNotNull();
        assertThat(pendiente.tipo()).isEqualTo("VINCULAR_SESION");
        assertThat(pendiente.sub()).isEqualTo("sub-google-d");
        assertThat(pendiente.correo()).isEqualTo("google-d@ejemplo.test");
        assertThat(pendiente.usuarioId()).isEqualTo(usuario.getId());
        assertThat(pendiente.tokenVersion()).isEqualTo(usuario.getTokenVersion());

        // Garantía: no se vincula en el callback
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
        assertThat(jdbc.queryForObject(
                "select count(*) from identidad_externa where usuario_id=? and proveedor='GOOGLE'",
                Long.class, usuario.getId())).isZero();
    }

    @Test
    void casoD_sinEmailVerified_redirigeErrorSinPendienteNiVinculo() throws IOException {
        Usuario usuario = usuarios.saveAndFlush(new Usuario(
                "Usuario Sesion", "sesion-d-noverif@ejemplo.test", "999111006",
                passwords.encode("ClaveD123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        long identidadesIniciales = identidades.count();

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        fijarPeticionAuth(request, "/perfil", "VINCULAR", usuario.getId(), usuario.getTokenVersion());
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationToken auth = auth("sub-google-d-noverif", "google-d-noverif@ejemplo.test", false, "Usuario D");
        handler.onAuthenticationSuccess(request, response, auth);

        assertThat(response.getRedirectedUrl()).startsWith("/acceso/google?resultado=error");
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith(CookiesGoogle.COOKIE_PENDIENTE + "="));
        assertThat(response.getHeaders("Set-Cookie")).noneMatch(c -> c.startsWith("BT_SESION="));
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    private OAuth2AuthenticationToken auth(String sub, String email, boolean emailVerified, String name) {
        Instant now = reloj.instant();
        Map<String, Object> claims = new HashMap<>();
        if (sub != null) claims.put("sub", sub);
        if (email != null) claims.put("email", email);
        claims.put("email_verified", emailVerified);
        if (name != null) claims.put("name", name);
        OidcIdToken idToken = new OidcIdToken("fake-id-token", now, now.plusSeconds(3600), claims);
        OidcUser oidcUser = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), idToken);
        return new OAuth2AuthenticationToken(oidcUser, oidcUser.getAuthorities(), "google");
    }

    private void fijarPeticionAuth(MockHttpServletRequest request, String returnUrl, String proposito, Long usuarioId, Integer tokenVersion) {
        var builder = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("test-client")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .scopes(Set.of("openid", "email", "profile"))
                .state("state123");
        Map<String, Object> attrs = new LinkedHashMap<>();
        if (returnUrl != null) attrs.put("returnUrl", returnUrl);
        if (proposito != null) attrs.put("proposito", proposito);
        if (usuarioId != null) attrs.put("usuarioId", usuarioId);
        if (tokenVersion != null) attrs.put("tokenVersion", tokenVersion);
        builder.attributes(attrs);
        request.setAttribute(OAuth2AuthorizationRequestCookieRepository.ATRIBUTO_PETICION_OAUTH, builder.build());
    }

    private String extraerValorCookie(String setCookieHeader, String nombreCookie) {
        assertThat(setCookieHeader).isNotNull();
        for (String parte : setCookieHeader.split(";")) {
            parte = parte.trim();
            if (parte.startsWith(nombreCookie + "=")) {
                return parte.substring((nombreCookie + "=").length());
            }
        }
        throw new AssertionError("Cookie " + nombreCookie + " no encontrada en: " + setCookieHeader);
    }
}
