package pe.barberturno.auth.google;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.auth.IdentidadExternaRepository;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.common.tenancy.ContextoNegocio;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.customers.ClienteRepository;
import pe.barberturno.platform.MembresiaRepository;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base de integración HTTP real para las pruebas de autenticación y vinculación con Google.
 * Provee servidor Tomcat en puerto dinámico, base de datos aislada, gestión de cookies y tokens CSRF.
 * Reutiliza la configuración de contexto y pool de PlataformaPruebaBase.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.maximum-pool-size=2", "spring.datasource.hikari.minimum-idle=1",
        "barberturno.admin.correo=", "barberturno.admin.password=", "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false",
        "barberturno.google.habilitado=true",
        "barberturno.google.client-id=fake-client-id",
        "barberturno.google.client-secret=fake-client-secret"})
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class GoogleAuthPruebaBase {

    static final String CLAVE = "ClaveFicticia123";

    @LocalServerPort
    int puerto;

    @Autowired
    JdbcNegocioPruebas sql;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager gestor;

    @Autowired
    DirectorioNegocios directorio;

    @Autowired
    ContextoNegocio contexto;

    @Autowired
    UsuarioRepository usuarios;

    @Autowired
    IdentidadExternaRepository identidades;

    @Autowired
    MembresiaRepository membresias;

    @Autowired
    ClienteRepository clientes;

    @Autowired
    PasswordEncoder passwords;

    @Autowired
    RelojAjustable reloj;

    @Autowired
    CookiesGoogle cookiesGoogle;

    @Autowired
    JsonMapper mapper;

    final List<Sesion> sesiones = new ArrayList<>();
    Usuario plataforma;
    Sesion admin;
    long a;
    long b;

    @BeforeEach
    void prepararBase() throws Exception {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
        plataforma = cuenta("plataforma");
        plataforma.habilitarAdministracionPlataforma();
        usuarios.saveAndFlush(plataforma);
        admin = login("plataforma");
        a = alta("a");
        b = alta("b");
    }

    @AfterEach
    void limpiarBase() {
        try {
            for (var sesion : sesiones) {
                sesion.cliente().close();
                sesion.cookies().getCookieStore().removeAll();
            }
            sesiones.clear();
            assertThat(contexto.delimitado()).isFalse();
        } finally {
            new TransactionTemplate(gestor).executeWithoutResult(tx ->
                    jdbc.update("update negocio set estado='ACTIVO' where slug='barberturno'"));
            LimpiezaBaseDatos.limpiar(sql);
        }
    }

    long alta(String slug) throws Exception {
        String json = "{\"nombre\":\"Negocio " + slug + "\",\"slug\":\"" + slug
                + "\",\"correoPropietario\":\"invitado-" + slug + "@ejemplo.test\"}";
        var respuesta = http(admin, "POST", "/api/plataforma/negocios", json, token(admin));
        assertThat(respuesta.statusCode()).isEqualTo(201);
        return mapper.readTree(respuesta.body()).get("id").asLong();
    }

    Usuario cuenta(String alias) {
        return usuarios.saveAndFlush(new Usuario("Persona " + alias, alias + "@ejemplo.test", "999000001",
                passwords.encode(CLAVE), Rol.CLIENTE, reloj.instant(), reloj.instant()));
    }

    Usuario cuentaSinPassword(String alias) {
        return usuarios.saveAndFlush(Usuario.crearClienteSinPassword("Persona " + alias, alias + "@ejemplo.test",
                "999000002", reloj.instant(), reloj.instant()));
    }

    Sesion login(String alias) throws Exception {
        return loginClave(alias, CLAVE);
    }

    Sesion loginClave(String alias, String clave) throws Exception {
        var sesion = anonima();
        assertThat(http(sesion, "GET", "/api/auth/sesion", null, null).statusCode()).isEqualTo(401);
        var r = http(sesion, "POST", "/api/auth/login",
                "{\"correo\":\"" + alias + "@ejemplo.test\",\"password\":\"" + clave + "\"}", token(sesion));
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(sesion.cookies().getCookieStore().getCookies()).anyMatch(c -> c.getName().equals("BT_SESION"));
        return sesion;
    }

    Sesion anonima() {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var sesion = new Sesion(cookies, HttpClient.newBuilder().cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build());
        sesiones.add(sesion);
        return sesion;
    }

    String token(Sesion sesion) {
        return sesion.cookies().getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue).findFirst().orElseThrow();
    }

    HttpResponse<String> http(Sesion sesion, String metodo, String ruta, String cuerpo, String csrf) throws Exception {
        return http(sesion, metodo, ruta, cuerpo, csrf, null);
    }

    HttpResponse<String> http(Sesion sesion, String metodo, String ruta, String cuerpo, String csrf, String accept) throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(20));
        if (csrf != null) peticion.header("X-XSRF-TOKEN", csrf);
        if (cuerpo != null) peticion.header("Content-Type", "application/json");
        if (accept != null) peticion.header("Accept", accept);
        return sesion.cliente().send(peticion.method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.ofString());
    }

    void fijarCookiePendiente(Sesion sesion, PendienteGoogleEstado estado) {
        MockHttpServletResponse mockResp = new MockHttpServletResponse();
        cookiesGoogle.emitirPendiente(estado, mockResp);
        String setCookie = mockResp.getHeader("Set-Cookie");
        HttpCookie cookie = HttpCookie.parse(setCookie).getFirst();
        sesion.cookies().getCookieStore().add(URI.create("http://127.0.0.1:" + puerto), cookie);
    }

    void fijarCookieInicio(Sesion sesion, long usuarioId, int tokenVersion) {
        MockHttpServletResponse mockResp = new MockHttpServletResponse();
        cookiesGoogle.emitirInicioVinculacion(usuarioId, tokenVersion, mockResp);
        String setCookie = mockResp.getHeader("Set-Cookie");
        HttpCookie cookie = HttpCookie.parse(setCookie).getFirst();
        sesion.cookies().getCookieStore().add(URI.create("http://127.0.0.1:" + puerto), cookie);
    }

    /**
     * Extrae ruta y consulta de una redirección Location de origen local.
     * @param location cabecera Location recibida
     * @return ruta relativa y query string
     */
    protected String relativa(String location) {
        URI uri = URI.create(location);
        if (uri.isAbsolute()) assertThat(uri.getHost()).isIn("127.0.0.1", "localhost");
        return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }

    public record Sesion(CookieManager cookies, HttpClient cliente) {
    }
}
