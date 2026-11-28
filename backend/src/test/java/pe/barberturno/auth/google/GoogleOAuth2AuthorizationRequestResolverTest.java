package pe.barberturno.auth.google;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import pe.barberturno.auth.google.dto.InicioVinculacionEstado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para GoogleOAuth2AuthorizationRequestResolver (V2-DA-126).
 * Verifica la validación y filtrado estricto de returnUrl, la asignación del propósito ENTRAR o VINCULAR,
 * y la presencia de parámetros PKCE (code_challenge S256 y code_verifier).
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
class GoogleOAuth2AuthorizationRequestResolverTest {

    private CookiesGoogle cookies;
    private GoogleOAuth2AuthorizationRequestResolver resolver;

    @BeforeEach
    void preparar() {
        ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId("test-google-client-id")
                .clientSecret("test-google-client-secret")
                .scope("openid", "email", "profile")
                .build();
        ClientRegistrationRepository repo = new InMemoryClientRegistrationRepository(google);
        cookies = Mockito.mock(CookiesGoogle.class);
        resolver = new GoogleOAuth2AuthorizationRequestResolver(repo, cookies);
    }

    @Test
    void resolve_returnUrlValido_loConservaEnAtributos() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setParameter("returnUrl", "/n/sur/reservar?papel=cliente");

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("returnUrl", "/n/sur/reservar?papel=cliente");
    }

    @Test
    void resolve_otroReturnUrlValido_loConservaEnAtributos() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setParameter("returnUrl", "/perfil");

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("returnUrl", "/perfil");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://malicioso.test/robo",
            "http://malicioso.test",
            "//malicioso.test/evasion",
            "javascript:alert(1)",
            "",
            "ftp://archivo.test",
            "/ruta\r\ninyeccion",
            "/ruta\ninyeccion"
    })
    void resolve_returnUrlInvalido_seDescarta(String returnUrlInvalido) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setParameter("returnUrl", returnUrlInvalido);

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).doesNotContainKey("returnUrl");
    }

    @Test
    void resolve_sinCookieInicio_asignaPropositoEntrar() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        when(cookies.leerInicioVinculacion(request)).thenReturn(null);

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("proposito", "ENTRAR");
        assertThat(peticion.getAttributes()).doesNotContainKey("usuarioId");
        assertThat(peticion.getAttributes()).doesNotContainKey("tokenVersion");
    }

    @Test
    void resolve_conCookieInicioValida_asignaPropositoVincularYPreservaUsuarioIdYTokenVersion() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        InicioVinculacionEstado inicio = new InicioVinculacionEstado("VINCULAR", 88L, 2, 9999999999L);
        when(cookies.leerInicioVinculacion(request)).thenReturn(inicio);

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("proposito", "VINCULAR");
        assertThat(peticion.getAttributes()).containsEntry("usuarioId", 88L);
        assertThat(peticion.getAttributes()).containsEntry("tokenVersion", 2);
    }

    @Test
    void resolve_conCookieInicioPropositoDistinto_asignaPropositoEntrar() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        InicioVinculacionEstado inicio = new InicioVinculacionEstado("OTRO", 88L, 2, 9999999999L);
        when(cookies.leerInicioVinculacion(request)).thenReturn(inicio);

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("proposito", "ENTRAR");
    }

    @Test
    void resolve_incluyePkceCodeChallengeYVerifier() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");

        OAuth2AuthorizationRequest peticion = resolver.resolve(request);

        assertThat(peticion).isNotNull();
        Map<String, Object> params = peticion.getAdditionalParameters();
        assertThat(params).containsKey("code_challenge");
        assertThat(params.get("code_challenge")).isNotNull().isInstanceOf(String.class)
                .asString().isNotBlank();
        assertThat(params).containsEntry("code_challenge_method", "S256");

        Map<String, Object> attrs = peticion.getAttributes();
        assertThat(attrs).containsKey("code_verifier");
        assertThat(attrs.get("code_verifier")).isNotNull().isInstanceOf(String.class)
                .asString().isNotBlank();
    }

    @Test
    void resolve_conIdentificadorDeClienteExplicito_personalizaAtributos() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        request.setParameter("returnUrl", "/perfil");

        OAuth2AuthorizationRequest peticion = resolver.resolve(request, "google");

        assertThat(peticion).isNotNull();
        assertThat(peticion.getAttributes()).containsEntry("returnUrl", "/perfil");
        assertThat(peticion.getAttributes()).containsEntry("proposito", "ENTRAR");
    }

    @Test
    void resolve_rutaNoCoincidente_devuelveNull() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/otra/ruta");
        assertThat(resolver.resolve(request)).isNull();
    }

    @Test
    void resolve_clienteInexistente_lanzaExcepcion() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/inexistente");
        assertThatThrownBy(() -> resolver.resolve(request))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
