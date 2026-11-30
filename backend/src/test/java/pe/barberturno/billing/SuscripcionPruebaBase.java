package pe.barberturno.billing;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import pe.barberturno.platform.Membresia;
import pe.barberturno.platform.MembresiaRepository;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.support.JdbcNegocioPruebas;
import pe.barberturno.support.LimpiezaBaseDatos;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fixtures HTTP y PostgreSQL aislados para las pruebas comerciales de suscripciones.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.hikari.maximum-pool-size=4", "spring.datasource.hikari.minimum-idle=1",
        "barberturno.admin.correo=", "barberturno.admin.password=", "barberturno.admin.nombre=",
        "barberturno.seguridad.cookie-secure=false", "barberturno.saas.registro-abierto=true"})
@Import(RelojAjustable.Configuracion.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
abstract class SuscripcionPruebaBase {
    static final String CLAVE = "ClavePrueba123";
    @LocalServerPort int puerto;
    @Autowired JdbcTemplate jdbc;
    @Autowired JdbcNegocioPruebas sql;
    @Autowired UsuarioRepository usuarios;
    @Autowired MembresiaRepository membresias;
    @Autowired PasswordEncoder passwords;
    @Autowired RelojAjustable reloj;
    @Autowired SuscripcionService suscripciones;
    @Autowired PlatformTransactionManager gestor;
    @Autowired JsonMapper mapper;
    final List<Sesion> sesiones = new ArrayList<>();
    long negocio;
    Usuario plataforma;

    @BeforeEach
    void prepararSuscripciones() throws Exception {
        LimpiezaBaseDatos.limpiar(sql);
        reloj.reiniciar();
        negocio = 1L;
        plataforma = cuenta("plataforma", Rol.ADMIN);
        plataforma.habilitarAdministracionPlataforma();
        usuarios.saveAndFlush(plataforma);
        sesion(plataforma);
    }

    @AfterEach
    void cerrarSuscripciones() {
        sesiones.clear();
        LimpiezaBaseDatos.limpiar(sql);
    }

    /**
     * Crea una cuenta ficticia con rol legado y contacto válido para el esquema de pruebas.
     * @param alias prefijo único del correo ficticio
     * @param rol categoría heredada, sin autoridad salvo la membresía
     * @return usuario persistido
     */
    Usuario cuenta(String alias, Rol rol) {
        Instant ahora = reloj.instant();
        return usuarios.saveAndFlush(new Usuario("Persona ficticia " + alias,
                alias + "@ejemplo.test", "999000001", passwords.encode(CLAVE),
                rol, rol == Rol.CLIENTE ? ahora : null, ahora));
    }

    /**
     * Asigna el rol de negocio explícitamente para las pruebas de aislamiento.
     * @param usuario identidad local del miembro
     * @param negocioId negocio al que se limita la membresía
     * @param rol rol de negocio sujeto al servicio
     */
    void miembro(Usuario usuario, long negocioId, RolNegocio rol) {
        membresias.save(new Membresia(negocioId, usuario.getId(), rol, reloj.instant()));
    }

    /**
     * Inicia sesión por HTTP para ejercitar las cookies y la revalidación real del principal.
     * @param usuario cuenta persistida
     * @return almacén de cookies de la sesión autenticada
     * @throws Exception si falla el inicio de sesión HTTP
     */
    Sesion sesion(Usuario usuario) throws Exception {
        Sesion sesion = anonima();
        var acceso = http(sesion, "POST", "/api/auth/login",
                "{\"correo\":\"" + usuario.getCorreo() + "\",\"password\":\"" + CLAVE + "\"}");
        if (acceso.statusCode() != 200) {
            throw new IllegalStateException("No se pudo iniciar la sesión de prueba.");
        }
        return sesion;
    }

    Sesion anonima() throws Exception {
        var cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        var cliente = HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var sesion = new Sesion(cookies, cliente);
        sesiones.add(sesion);
        http(sesion, "GET", "/api/auth/sesion", null);
        return sesion;
    }

    /**
     * Obtiene el token XSRF público que se presenta junto a toda escritura.
     * @param sesion almacén con cookie CSRF ya emitida
     * @return valor CSRF legible emitido por SecurityConfig
     */
    String csrf(Sesion sesion) {
        return sesion.cookies().getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                .map(HttpCookie::getValue).findFirst().orElseThrow();
    }

    HttpResponse<String> http(Sesion sesion, String metodo, String ruta, String cuerpo) throws Exception {
        return http(sesion, metodo, ruta, cuerpo, null);
    }

    HttpResponse<String> http(Sesion sesion, String metodo, String ruta, String cuerpo, String papel)
            throws Exception {
        var peticion = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .timeout(Duration.ofSeconds(20));
        if (!metodo.equals("GET")) peticion.header("X-XSRF-TOKEN", csrf(sesion));
        if (papel != null) peticion.header("X-BT-Papel", papel);
        if (cuerpo != null) peticion.header("Content-Type", "application/json");
        return sesion.cliente().send(peticion.method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(cuerpo)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Crea un negocio de prueba y su suscripción piloto dentro de una transacción.
     * @param slug identificador ficticio único
     * @return id creado por PostgreSQL
     */
    long crearNegocioPiloto(String slug) {
        return new TransactionTemplate(gestor).execute(tx -> {
            long id = jdbc.queryForObject("""
                    insert into negocio(slug,nombre,creado_en,actualizado_en)
                    values (?, 'Negocio ficticio', ?, ?) returning id
                    """, Long.class, slug, java.sql.Timestamp.from(reloj.instant()), java.sql.Timestamp.from(reloj.instant()));
            suscripciones.crearPiloto(id, reloj.instant());
            return id;
        });
    }

    record Sesion(CookieManager cookies, HttpClient cliente) { }
}
