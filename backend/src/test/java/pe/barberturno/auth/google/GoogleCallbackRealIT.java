package pe.barberturno.auth.google;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.support.RelojAjustable;
import pe.barberturno.users.Rol;
import pe.barberturno.users.Usuario;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas de integración de retorno real para Google OAuth2 con un proveedor OIDC falso (V2-DA-126 y V2-DA-128).
 * Monta un servidor OIDC local que firma id_token con Nimbus RS256, expone JWKS y valida todo el ciclo de autorización,
 * incluyendo PKCE, state, nonce, la cookie efímera BT_OAUTH de un solo uso y los casos A (cuenta vinculada) y B (completar).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public class GoogleCallbackRealIT extends GoogleAuthPruebaBase {

    private static final String EMISOR_OIDC = "https://accounts.google.com";

    private static final HttpServer fakeServer;
    private static final int fakeServerPort;
    private static final JWSSigner signer;
    private static final String jwksJson;

    private static volatile String proximoSub = "sub-test";
    private static volatile String proximoEmail = "test@ejemplo.test";
    private static volatile boolean proximoEmailVerified = true;
    private static volatile String proximoName = "Nombre Test";
    private static volatile String proximoNonce = "nonce-test";

    static {
        try {
            RSAKey rsaJWK = new RSAKeyGenerator(2048)
                    .keyID("fake-key-id")
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
            signer = new RSASSASigner(rsaJWK.toRSAPrivateKey());
            JWKSet jwkSet = new JWKSet(rsaJWK.toPublicJWK());
            jwksJson = jwkSet.toString();

            fakeServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            fakeServer.setExecutor(Executors.newCachedThreadPool());

            fakeServer.createContext("/auth", exchange -> {
                byte[] resp = "OK".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, resp.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resp);
                }
            });

            fakeServer.createContext("/jwks", exchange -> {
                byte[] resp = jwksJson.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resp);
                }
            });

            fakeServer.createContext("/token", exchange -> {
                try {
                    Instant ahora = RelojAjustable.INICIAL;
                    JWTClaimsSet claims = new JWTClaimsSet.Builder()
                            .issuer(EMISOR_OIDC)
                            .subject(proximoSub)
                            .audience("fake-google-client-id")
                            .claim("email", proximoEmail)
                            .claim("email_verified", proximoEmailVerified)
                            .claim("name", proximoName)
                            .claim("nonce", proximoNonce)
                            .issueTime(Date.from(ahora.minusSeconds(10)))
                            .expirationTime(Date.from(ahora.plus(Duration.ofDays(365))))
                            .build();

                    SignedJWT signedJWT = new SignedJWT(
                            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("fake-key-id").build(),
                            claims);
                    signedJWT.sign(signer);
                    String idToken = signedJWT.serialize();

                    String body = "{\"access_token\":\"fake-access-token\",\"token_type\":\"Bearer\",\"expires_in\":3600,\"scope\":\"openid email profile\",\"id_token\":\""
                            + idToken + "\"}";
                    byte[] resp = body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, resp.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(resp);
                    }
                } catch (Exception e) {
                    exchange.sendResponseHeaders(500, -1);
                }
            });

            fakeServer.createContext("/userinfo", exchange -> {
                String body = "{\"sub\":\"" + proximoSub + "\",\"email\":\"" + proximoEmail
                        + "\",\"email_verified\":" + proximoEmailVerified + ",\"name\":\"" + proximoName + "\"}";
                byte[] resp = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(resp);
                }
            });

            fakeServer.start();
            fakeServerPort = fakeServer.getAddress().getPort();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * Detiene el servidor HTTP OIDC falso tras la ejecución de toda la suite.
     */
    @AfterAll
    public static void detenerServidor() {
        if (fakeServer != null) {
            fakeServer.stop(0);
        }
    }

    /**
     * Sobrescribe las propiedades de configuración para habilitar Google OAuth2 apuntando al proveedor falso.
     * @param registry registro dinámico de propiedades de Spring Boot
     */
    @DynamicPropertySource
    public static void registrarPropiedadesOidc(DynamicPropertyRegistry registry) {
        registry.add("barberturno.google.habilitado", () -> "true");
        registry.add("barberturno.google.client-id", () -> "fake-google-client-id");
        registry.add("barberturno.google.client-secret", () -> "fake-google-client-secret");
        registry.add("barberturno.google.issuer-uri", () -> EMISOR_OIDC);
        registry.add("barberturno.google.authorization-uri", () -> "http://127.0.0.1:" + fakeServerPort + "/auth");
        registry.add("barberturno.google.token-uri", () -> "http://127.0.0.1:" + fakeServerPort + "/token");
        registry.add("barberturno.google.jwk-set-uri", () -> "http://127.0.0.1:" + fakeServerPort + "/jwks");
        registry.add("barberturno.google.user-info-uri", () -> "http://127.0.0.1:" + fakeServerPort + "/userinfo");
    }

    @BeforeEach
    void resetearEstadoOidc() {
        proximoSub = "sub-test";
        proximoEmail = "test@ejemplo.test";
        proximoEmailVerified = true;
        proximoName = "Nombre Test";
        proximoNonce = "nonce-test";
    }

    @Test
    void recorrido_paso1_iniciaAutorizacion_devuelve302HaciaProveedorConParametrosYCookieOAuth() throws Exception {
        Sesion sesion = anonima();
        HttpResponse<String> resp = http(sesion, "GET", "/oauth2/authorization/google?returnUrl=/n/a/reservar", null, null);

        assertThat(resp.statusCode()).isEqualTo(302);
        String location = resp.headers().firstValue("Location").orElseThrow();
        assertThat(location).startsWith("http://127.0.0.1:" + fakeServerPort + "/auth");

        Map<String, String> params = extraerParametros(location);
        assertThat(params.get("client_id")).isEqualTo("fake-google-client-id");
        assertThat(params.get("response_type")).isEqualTo("code");
        assertThat(params.get("scope")).isEqualTo("openid email profile");
        assertThat(params.get("state")).isNotBlank();
        assertThat(params.get("nonce")).isNotBlank();
        assertThat(params.get("code_challenge")).isNotBlank();
        assertThat(params.get("code_challenge_method")).isEqualTo("S256");

        // Verifica la emisión de la cookie firmada BT_OAUTH
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_OAUTH.equals(c.getName()) && !c.getValue().isBlank());
    }

    @Test
    void casoA_cuentaVinculada_iniciaSesionYRedirigeOk() throws Exception {
        Usuario usuario = usuarios.saveAndFlush(new Usuario(
                "Cliente Vinculado A", "vinculado-a@ejemplo.test", "999111888",
                passwords.encode("ClaveA123"), Rol.CLIENTE, reloj.instant(), reloj.instant()));

        Instant pasado = reloj.instant().minus(Duration.ofHours(3));
        identidades.saveAndFlush(new IdentidadExterna(
                usuario, "GOOGLE", "sub-caso-a-real", "vinculado-a@ejemplo.test", pasado));

        long usuariosIniciales = usuarios.count();
        long identidadesIniciales = identidades.count();

        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoSub = "sub-caso-a-real";
        proximoEmail = "vinculado-a@ejemplo.test";
        proximoEmailVerified = true;
        proximoName = "Cliente Vinculado A";
        proximoNonce = inicio.nonce();

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-valido-a&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).isEqualTo("/acceso/google?resultado=ok&returnUrl=%2Fn%2Fa%2Freservar");

        // Emite BT_SESION y XSRF-TOKEN
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "BT_SESION".equals(c.getName()) && !c.getValue().isBlank());
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> "XSRF-TOKEN".equals(c.getName()) && !c.getValue().isBlank());

        // Actualiza ultimo_uso_en en la base de datos
        List<Map<String, Object>> filas = jdbc.queryForList(
                "SELECT ultimo_uso_en FROM identidad_externa WHERE proveedor='GOOGLE' AND sujeto=?",
                "sub-caso-a-real");
        assertThat(filas).hasSize(1);
        assertThat(filas.getFirst().get("ultimo_uso_en")).isNotNull();

        // Garantía: no se crearon usuarios ni identidades nuevas
        assertThat(usuarios.count()).isEqualTo(usuariosIniciales);
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    @Test
    void casoB_subNuevo_emitePendienteYRedirigeCompletar() throws Exception {
        long usuariosIniciales = usuarios.count();
        long identidadesIniciales = identidades.count();

        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoSub = "sub-nuevo-b-real";
        proximoEmail = "nuevo-b-real@ejemplo.test";
        proximoEmailVerified = true;
        proximoName = "Nuevo B Real";
        proximoNonce = inicio.nonce();

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-valido-b&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).isEqualTo("/acceso/google?resultado=completar&returnUrl=%2Fn%2Fa%2Freservar");

        // Emite BT_GOOGLE_PENDIENTE, nunca BT_SESION
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()) && !c.getValue().isBlank());
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));

        // Garantía: no crea cuenta ni identidad en la BD
        assertThat(usuarios.count()).isEqualTo(usuariosIniciales);
        assertThat(identidades.count()).isEqualTo(identidadesIniciales);
    }

    @Test
    void callback_stateAlterado_redirigeError() throws Exception {
        Sesion sesion = anonima();
        iniciarAutorizacion(sesion, "/n/a/reservar");

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-x&state=state-manipulado-invalido", null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> CookiesGoogle.COOKIE_PENDIENTE.equals(c.getName()));
    }

    @Test
    void callback_nonceAlteradoEnToken_springLoRechazaYRedirigeError() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoSub = "sub-nonce-invalido";
        proximoEmail = "nonce-inv@ejemplo.test";
        proximoEmailVerified = true;
        proximoName = "Nonce Invalido";
        proximoNonce = inicio.nonce() + "-alterado";

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-nonce-inv&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_sinCookieOAuth_redirigeError() throws Exception {
        Sesion sesion = anonima();
        // Sin llamada a /oauth2/authorization/google -> sin cookie BT_OAUTH
        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-sin-cookie&state=state-invalido", null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_reutilizarMismoStateConCookieYaConsumida_redirigeError() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoSub = "sub-reutilizar";
        proximoEmail = "reutilizar@ejemplo.test";
        proximoEmailVerified = true;
        proximoName = "Reutilizar";
        proximoNonce = inicio.nonce();

        // Primer retorno exitoso: consume la cookie BT_OAUTH
        HttpResponse<String> r1 = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-1&state=" + inicio.state(), null, null);
        assertThat(r1.statusCode()).isEqualTo(302);
        assertThat(relativa(r1.headers().firstValue("Location").orElseThrow()))
                .isEqualTo("/acceso/google?resultado=completar&returnUrl=%2Fn%2Fa%2Freservar");

        // Segundo retorno con el mismo state y la cookie ya consumida/expirada
        HttpResponse<String> r2 = http(sesion, "GET",
                "/login/oauth2/code/google?code=codigo-2&state=" + inicio.state(), null, null);
        assertThat(r2.statusCode()).isEqualTo(302);
        String locationR2 = relativa(r2.headers().firstValue("Location").orElseThrow());
        assertThat(locationR2).startsWith("/acceso/google?resultado=error");
    }

    private record DatosInicioAuth(String state, String nonce, String location) {
    }

    private DatosInicioAuth iniciarAutorizacion(Sesion sesion, String returnUrl) throws Exception {
        String ruta = "/oauth2/authorization/google" + (returnUrl != null ? "?returnUrl=" + returnUrl : "");
        HttpResponse<String> resp = http(sesion, "GET", ruta, null, null);
        assertThat(resp.statusCode()).isEqualTo(302);
        String location = resp.headers().firstValue("Location").orElseThrow();
        Map<String, String> params = extraerParametros(location);
        String state = params.get("state");
        String nonce = params.get("nonce");
        assertThat(state).isNotBlank();
        assertThat(nonce).isNotBlank();
        return new DatosInicioAuth(state, nonce, location);
    }

    private Map<String, String> extraerParametros(String uriCompleta) {
        URI uri = URI.create(uriCompleta);
        String query = uri.getQuery();
        Map<String, String> params = new HashMap<>();
        if (query != null) {
            for (String param : query.split("&")) {
                String[] partes = param.split("=", 2);
                String clave = URLDecoder.decode(partes[0], StandardCharsets.UTF_8);
                String valor = partes.length > 1 ? URLDecoder.decode(partes[1], StandardCharsets.UTF_8) : "";
                params.put(clave, valor);
            }
        }
        return params;
    }

    /**
     * Tomcat puede devolver la redirección con el origen completo; solo se admite el mismo origen.
     * @param location cabecera Location recibida
     * @return ruta y consulta, sin el origen
     */
    private String relativa(String location) {
        URI uri = URI.create(location);
        if (uri.isAbsolute()) assertThat(uri.getHost()).isIn("127.0.0.1", "localhost");
        return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }
}
