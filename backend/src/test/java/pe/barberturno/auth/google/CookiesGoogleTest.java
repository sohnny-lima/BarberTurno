package pe.barberturno.auth.google;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import pe.barberturno.auth.google.dto.InicioVinculacionEstado;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.auth.google.dto.SolicitudOAuthEstado;
import pe.barberturno.support.RelojAjustable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pruebas unitarias para CookiesGoogle (V2-DA-126 y V2-DA-128).
 * Valida la emisión, lectura, integridad HMAC-SHA256, expiración con reloj fijo y formato JSON sin serialización Java.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class CookiesGoogleTest {

    private static final byte[] CLAVE_BYTES = "secreto-ficticio-para-hmac-sha-256-de-al-menos-32-bytes!".getBytes(StandardCharsets.UTF_8);
    private static final Instant AHORA = Instant.parse("2026-11-28T12:00:00Z");

    private SecretKey claveJwt;
    private RelojAjustable reloj;
    private CookiesGoogle cookies;

    @BeforeEach
    void preparar() {
        claveJwt = new SecretKeySpec(CLAVE_BYTES, "HmacSHA256");
        reloj = new RelojAjustable();
        reloj.fijar(AHORA);
        cookies = new CookiesGoogle(claveJwt, false, reloj);
    }

    @Test
    void solicitudOAuth_idaYVuelta_conservaTodosLosCampos() {
        long exp = reloj.instant().plus(Duration.ofMinutes(5)).getEpochSecond();
        SolicitudOAuthEstado original = new SolicitudOAuthEstado(
                "https://accounts.google.com/o/oauth2/v2/auth",
                "client-id-ficticio",
                "http://localhost:8080/login/oauth2/code/google",
                Set.of("openid", "email", "profile"),
                "state-aleatorio-123",
                Map.of("code_challenge", "chal-xyz", "code_challenge_method", "S256"),
                Map.of("returnUrl", "/n/sur/reservar", "proposito", "ENTRAR"),
                exp
        );

        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.guardarSolicitudOAuth(original, response);

        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull().contains(CookiesGoogle.COOKIE_OAUTH + "=");
        assertThat(setCookie).contains("Max-Age=300").contains("HttpOnly").contains("SameSite=Lax");

        String valorCookie = extraerValorCookie(setCookie, CookiesGoogle.COOKIE_OAUTH);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_OAUTH, valorCookie));

        SolicitudOAuthEstado leido = cookies.leerSolicitudOAuth(request);
        assertThat(leido).isNotNull();
        assertThat(leido.authorizationUri()).isEqualTo(original.authorizationUri());
        assertThat(leido.clientId()).isEqualTo(original.clientId());
        assertThat(leido.redirectUri()).isEqualTo(original.redirectUri());
        assertThat(leido.scopes()).isEqualTo(original.scopes());
        assertThat(leido.state()).isEqualTo(original.state());
        assertThat(leido.additionalParameters()).isEqualTo(original.additionalParameters());
        assertThat(leido.attributes()).isEqualTo(original.attributes());
        assertThat(leido.exp()).isEqualTo(original.exp());
    }

    @Test
    void inicioVinculacion_idaYVuelta_conservaValoresYProposito() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirInicioVinculacion(42L, 3, response);

        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull().contains(CookiesGoogle.COOKIE_INICIO + "=");
        assertThat(setCookie).contains("Max-Age=300");

        String valor = extraerValorCookie(setCookie, CookiesGoogle.COOKIE_INICIO);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, valor));

        InicioVinculacionEstado leido = cookies.leerInicioVinculacion(request);
        assertThat(leido).isNotNull();
        assertThat(leido.proposito()).isEqualTo("VINCULAR");
        assertThat(leido.usuarioId()).isEqualTo(42L);
        assertThat(leido.tokenVersion()).isEqualTo(3);
        assertThat(leido.exp()).isEqualTo(reloj.instant().plus(Duration.ofMinutes(5)).getEpochSecond());
    }

    @Test
    void pendienteGoogle_idaYVuelta_conservaDatosCompletos() {
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado original = new PendienteGoogleEstado(
                "REGISTRO", "sub-google-12345", "usuario@ejemplo.test", "Nombre Ficticio",
                null, null, exp);

        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirPendiente(original, response);

        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull().contains(CookiesGoogle.COOKIE_PENDIENTE + "=");
        assertThat(setCookie).contains("Max-Age=600");

        String valor = extraerValorCookie(setCookie, CookiesGoogle.COOKIE_PENDIENTE);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, valor));

        PendienteGoogleEstado leido = cookies.leerPendiente(request);
        assertThat(leido).isNotNull();
        assertThat(leido.tipo()).isEqualTo("REGISTRO");
        assertThat(leido.sub()).isEqualTo("sub-google-12345");
        assertThat(leido.correo()).isEqualTo("usuario@ejemplo.test");
        assertThat(leido.nombre()).isEqualTo("Nombre Ficticio");
        assertThat(leido.usuarioId()).isNull();
        assertThat(leido.tokenVersion()).isNull();
        assertThat(leido.exp()).isEqualTo(exp);
    }

    @Test
    void firmaAlterada_rechazaCookie() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirInicioVinculacion(10L, 1, response);
        String valorOriginal = extraerValorCookie(response.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_INICIO);

        int punto = valorOriginal.indexOf('.');
        String payloadB64 = valorOriginal.substring(0, punto);
        String firmaOriginalB64 = valorOriginal.substring(punto + 1);
        // Alterar el último carácter de la firma Base64
        char ultimoChar = firmaOriginalB64.charAt(firmaOriginalB64.length() - 1);
        char alterado = (ultimoChar == 'A') ? 'B' : 'A';
        String firmaAlterada = firmaOriginalB64.substring(0, firmaOriginalB64.length() - 1) + alterado;
        String cookieCorrupta = payloadB64 + "." + firmaAlterada;

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, cookieCorrupta));

        assertThat(cookies.leerInicioVinculacion(request)).isNull();
    }

    @Test
    void contenidoAlterado_rechazaCookie() {
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado original = new PendienteGoogleEstado(
                "REGISTRO", "sub-1", "user@ejemplo.test", "Nombre", null, null, exp);

        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirPendiente(original, response);
        String valorOriginal = extraerValorCookie(response.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_PENDIENTE);

        int punto = valorOriginal.indexOf('.');
        String payloadB64 = valorOriginal.substring(0, punto);
        String firmaB64 = valorOriginal.substring(punto + 1);

        // Modificar el payload Base64 sin recalcular la firma
        byte[] payloadBytes = Base64.getUrlDecoder().decode(payloadB64);
        payloadBytes[5] = (byte) (payloadBytes[5] ^ 0xFF);
        String payloadCorrupto = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadBytes);
        String cookieCorrupta = payloadCorrupto + "." + firmaB64;

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, cookieCorrupta));

        assertThat(cookies.leerPendiente(request)).isNull();
    }

    @Test
    void cookieCaducada_conClockAvanzado_devuelveNull() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirInicioVinculacion(20L, 0, response);
        String valor = extraerValorCookie(response.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_INICIO);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, valor));

        // Inmediatamente es válida
        assertThat(cookies.leerInicioVinculacion(request)).isNotNull();

        // Tras 5 minutos y 1 segundo, expira
        reloj.adelantar(Duration.ofSeconds(301));
        assertThat(cookies.leerInicioVinculacion(request)).isNull();
    }

    @Test
    void consumirPendiente_eliminaCookieEnRespuestaGarantizandoUnSoloUso() {
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado original = new PendienteGoogleEstado(
                "VINCULAR_SESION", "sub-d", "correo@ejemplo.test", "Nombre", 50L, 2, exp);

        MockHttpServletResponse responseEmision = new MockHttpServletResponse();
        cookies.emitirPendiente(original, responseEmision);
        String valor = extraerValorCookie(responseEmision.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_PENDIENTE);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_PENDIENTE, valor));

        MockHttpServletResponse responseConsumo = new MockHttpServletResponse();
        PendienteGoogleEstado consumido = cookies.consumirPendiente(request, responseConsumo);

        assertThat(consumido).isNotNull();
        assertThat(consumido.usuarioId()).isEqualTo(50L);

        // La respuesta contiene la orden de expiración inmediata Max-Age=0
        String setCookieBorrado = responseConsumo.getHeader("Set-Cookie");
        assertThat(setCookieBorrado).isNotNull().contains(CookiesGoogle.COOKIE_PENDIENTE + "=");
        assertThat(setCookieBorrado).contains("Max-Age=0");
    }

    @Test
    void borrarSolicitudOAuth_borrarInicioVinculacion_emitenMaxAgeCero() {
        MockHttpServletResponse respOAuth = new MockHttpServletResponse();
        cookies.borrarSolicitudOAuth(respOAuth);
        assertThat(respOAuth.getHeader("Set-Cookie")).contains(CookiesGoogle.COOKIE_OAUTH + "=").contains("Max-Age=0");

        MockHttpServletResponse respInicio = new MockHttpServletResponse();
        cookies.borrarInicioVinculacion(respInicio);
        assertThat(respInicio.getHeader("Set-Cookie")).contains(CookiesGoogle.COOKIE_INICIO + "=").contains("Max-Age=0");

        MockHttpServletResponse respPendiente = new MockHttpServletResponse();
        cookies.borrarPendiente(respPendiente);
        assertThat(respPendiente.getHeader("Set-Cookie")).contains(CookiesGoogle.COOKIE_PENDIENTE + "=").contains("Max-Age=0");
    }

    @Test
    void sinSerializacionJava_formatoEsJsonPuro() {
        long exp = reloj.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado estado = new PendienteGoogleEstado(
                "REGISTRO", "sub-prueba", "prueba@ejemplo.test", "Nombre", null, null, exp);

        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirPendiente(estado, response);
        String valor = extraerValorCookie(response.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_PENDIENTE);

        String payloadB64 = valor.substring(0, valor.indexOf('.'));
        byte[] payloadBytes = Base64.getUrlDecoder().decode(payloadB64);

        // No contiene los bytes mágicos de serialización Java ObjectOutputStream (0xAC 0xED)
        assertThat(payloadBytes.length).isGreaterThanOrEqualTo(2);
        boolean esSerializacionJava = (payloadBytes[0] == (byte) 0xAC && payloadBytes[1] == (byte) 0xED);
        assertThat(esSerializacionJava).as("No debe usar serialización Java").isFalse();

        // Es JSON legible que inicia con '{' y contiene campos esperados
        String jsonTexto = new String(payloadBytes, StandardCharsets.UTF_8);
        assertThat(jsonTexto).startsWith("{").contains("\"tipo\":\"REGISTRO\"").contains("\"sub\":\"sub-prueba\"");
    }

    @Test
    void cookiesDuplicadasMismoNombre_devuelveNullPorAmbiguedad() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        cookies.emitirInicioVinculacion(10L, 0, response);
        String valor = extraerValorCookie(response.getHeader("Set-Cookie"), CookiesGoogle.COOKIE_INICIO);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie(CookiesGoogle.COOKIE_INICIO, valor),
                new Cookie(CookiesGoogle.COOKIE_INICIO, valor)
        );

        assertThat(cookies.leerInicioVinculacion(request)).isNull();
    }

    @Test
    void cookieMalformada_sinPuntoOSinFirma_devuelveNull() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, "valor-sin-punto-separador"));
        assertThat(cookies.leerInicioVinculacion(request)).isNull();

        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, ".firma-sin-payload"));
        assertThat(cookies.leerInicioVinculacion(request)).isNull();

        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, "payload-sin-firma."));
        assertThat(cookies.leerInicioVinculacion(request)).isNull();

        request.setCookies(new Cookie(CookiesGoogle.COOKIE_INICIO, ""));
        assertThat(cookies.leerInicioVinculacion(request)).isNull();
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
