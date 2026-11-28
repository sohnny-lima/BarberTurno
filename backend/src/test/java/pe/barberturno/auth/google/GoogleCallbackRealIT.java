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
    private static final JWSSigner otroSigner;
    private static final String jwksJson;
    private static final Map<String, String> codigosYChallenges = new java.util.concurrent.ConcurrentHashMap<>();

    private static volatile String proximoSub = "sub-test";
    private static volatile String proximoEmail = "test@ejemplo.test";
    private static volatile boolean proximoEmailVerified = true;
    private static volatile String proximoName = "Nombre Test";
    private static volatile String proximoNonce = "nonce-test";
    private static volatile JWSSigner proximoSigner;
    private static volatile String proximoKeyId = "fake-key-id";
    private static volatile String proximoIssuer = EMISOR_OIDC;
    private static volatile String proximoAudience = "fake-google-client-id";
    private static volatile Date proximoExpirationTime = null;

    static {
        try {
            RSAKey rsaJWK = new RSAKeyGenerator(2048)
                    .keyID("fake-key-id")
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
            signer = new RSASSASigner(rsaJWK.toRSAPrivateKey());
            JWKSet jwkSet = new JWKSet(rsaJWK.toPublicJWK());
            jwksJson = jwkSet.toString();

            RSAKey otraRsaJWK = new RSAKeyGenerator(2048)
                    .keyID("otra-key-id")
                    .algorithm(JWSAlgorithm.RS256)
                    .generate();
            otroSigner = new RSASSASigner(otraRsaJWK.toRSAPrivateKey());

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
                    String bodyStr = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    Map<String, String> formParams = new HashMap<>();
                    for (String par : bodyStr.split("&")) {
                        String[] partes = par.split("=", 2);
                        if (partes.length == 2) {
                            formParams.put(URLDecoder.decode(partes[0], StandardCharsets.UTF_8),
                                           URLDecoder.decode(partes[1], StandardCharsets.UTF_8));
                        }
                    }

                    String code = formParams.get("code");
                    String codeVerifier = formParams.get("code_verifier");

                    // Comprobación estricta de PKCE: el código debe estar emitido y SHA256(code_verifier) == code_challenge
                    String challengeEsperado = (code != null) ? codigosYChallenges.remove(code) : null;
                    if (challengeEsperado == null || codeVerifier == null) {
                        byte[] err = "{\"error\":\"invalid_grant\"}".getBytes(StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type", "application/json");
                        exchange.sendResponseHeaders(400, err.length);
                        try (OutputStream os = exchange.getResponseBody()) {
                            os.write(err);
                        }
                        return;
                    }

                    java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
                    byte[] digest = md.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
                    String challengeCalculado = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest);

                    if (!challengeEsperado.equals(challengeCalculado)) {
                        byte[] err = "{\"error\":\"invalid_grant\"}".getBytes(StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type", "application/json");
                        exchange.sendResponseHeaders(400, err.length);
                        try (OutputStream os = exchange.getResponseBody()) {
                            os.write(err);
                        }
                        return;
                    }

                    Instant ahora = RelojAjustable.INICIAL;
                    Date expDate = (proximoExpirationTime != null)
                            ? proximoExpirationTime
                            : Date.from(ahora.plus(Duration.ofDays(365)));

                    JWTClaimsSet claims = new JWTClaimsSet.Builder()
                            .issuer(proximoIssuer)
                            .subject(proximoSub)
                            .audience(proximoAudience)
                            .claim("email", proximoEmail)
                            .claim("email_verified", proximoEmailVerified)
                            .claim("name", proximoName)
                            .claim("nonce", proximoNonce)
                            .issueTime(Date.from(ahora.minusSeconds(10)))
                            .expirationTime(expDate)
                            .build();

                    JWSSigner actualSigner = (proximoSigner != null) ? proximoSigner : signer;
                    String actualKeyId = (proximoKeyId != null) ? proximoKeyId : "fake-key-id";
                    SignedJWT signedJWT = new SignedJWT(
                            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(actualKeyId).build(),
                            claims);
                    signedJWT.sign(actualSigner);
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
        proximoSigner = signer;
        proximoKeyId = "fake-key-id";
        proximoIssuer = EMISOR_OIDC;
        proximoAudience = "fake-google-client-id";
        proximoExpirationTime = null;
        codigosYChallenges.clear();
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

        String codeA = emitirCodigo(inicio.codeChallenge());
        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + codeA + "&state=" + inicio.state(), null, null);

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

        String codeB = emitirCodigo(inicio.codeChallenge());
        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + codeB + "&state=" + inicio.state(), null, null);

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

        String codeNonce = emitirCodigo(inicio.codeChallenge());
        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + codeNonce + "&state=" + inicio.state(), null, null);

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

        String code1 = emitirCodigo(inicio.codeChallenge());
        // Primer retorno exitoso: consume la cookie BT_OAUTH
        HttpResponse<String> r1 = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + code1 + "&state=" + inicio.state(), null, null);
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

    @Test
    void inicioAutorizacion_conCookieInicio_consumeCookieInicioConMaxAgeCero() throws Exception {
        Usuario usuario = cuenta("inicio-consumo");
        Sesion sesion = login("inicio-consumo");
        fijarCookieInicio(sesion, usuario.getId(), usuario.getTokenVersion());

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .anyMatch(c -> CookiesGoogle.COOKIE_INICIO.equals(c.getName()));

        HttpResponse<String> resp = http(sesion, "GET", "/oauth2/authorization/google?returnUrl=/perfil", null, null);
        assertThat(resp.statusCode()).isEqualTo(302);

        List<String> setCookies = resp.headers().allValues("Set-Cookie");
        assertThat(setCookies).anyMatch(c -> c.startsWith(CookiesGoogle.COOKIE_INICIO + "=")
                && (c.contains("Max-Age=0") || c.contains("max-age=0")));
        assertThat(setCookies).anyMatch(c -> c.startsWith(CookiesGoogle.COOKIE_OAUTH + "="));
    }

    @Test
    void callback_codeVerifierIncorrecto_terminaEnResultadoErrorSinSesion() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoNonce = inicio.nonce();
        // Emitimos el código ligado a un code_challenge alterado
        String codeInvalido = emitirCodigo(inicio.codeChallenge() + "-alterado-pkce");

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + codeInvalido + "&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_tokenFirmaConOtraClave_terminaEnResultadoErrorSinSesion() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoSigner = otroSigner;
        proximoKeyId = "otra-key-id";
        proximoNonce = inicio.nonce();
        String code = emitirCodigo(inicio.codeChallenge());

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + code + "&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_tokenIssuerAjeno_terminaEnResultadoErrorSinSesion() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoIssuer = "https://emisor-ajeno.ejemplo.test";
        proximoNonce = inicio.nonce();
        String code = emitirCodigo(inicio.codeChallenge());

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + code + "&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_tokenAudienceAjeno_terminaEnResultadoErrorSinSesion() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoAudience = "cliente-ajeno-no-autorizado";
        proximoNonce = inicio.nonce();
        String code = emitirCodigo(inicio.codeChallenge());

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + code + "&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    @Test
    void callback_tokenExpirado_terminaEnResultadoErrorSinSesion() throws Exception {
        Sesion sesion = anonima();
        DatosInicioAuth inicio = iniciarAutorizacion(sesion, "/n/a/reservar");

        proximoExpirationTime = Date.from(RelojAjustable.INICIAL.minus(Duration.ofHours(2)));
        proximoNonce = inicio.nonce();
        String code = emitirCodigo(inicio.codeChallenge());

        HttpResponse<String> callback = http(sesion, "GET",
                "/login/oauth2/code/google?code=" + code + "&state=" + inicio.state(), null, null);

        assertThat(callback.statusCode()).isEqualTo(302);
        String location = relativa(callback.headers().firstValue("Location").orElseThrow());
        assertThat(location).startsWith("/acceso/google?resultado=error");

        assertThat(sesion.cookies().getCookieStore().getCookies())
                .noneMatch(c -> "BT_SESION".equals(c.getName()));
    }

    private static String emitirCodigo(String codeChallenge) {
        String code = "code-" + java.util.UUID.randomUUID();
        codigosYChallenges.put(code, codeChallenge);
        return code;
    }

    private record DatosInicioAuth(String state, String nonce, String codeChallenge, String location) {
    }

    private DatosInicioAuth iniciarAutorizacion(Sesion sesion, String returnUrl) throws Exception {
        String ruta = "/oauth2/authorization/google" + (returnUrl != null ? "?returnUrl=" + returnUrl : "");
        HttpResponse<String> resp = http(sesion, "GET", ruta, null, null);
        assertThat(resp.statusCode()).isEqualTo(302);
        String location = resp.headers().firstValue("Location").orElseThrow();
        Map<String, String> params = extraerParametros(location);
        String state = params.get("state");
        String nonce = params.get("nonce");
        String codeChallenge = params.get("code_challenge");
        assertThat(state).isNotBlank();
        assertThat(nonce).isNotBlank();
        assertThat(codeChallenge).isNotBlank();
        return new DatosInicioAuth(state, nonce, codeChallenge, location);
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
}
