package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import pe.barberturno.auth.google.dto.InicioVinculacionEstado;

/**
 * Resolutor personalizado para peticiones de autorización OAuth2 de Google con PKCE (V2-DA-126).
 * Valida y preserva el parámetro returnUrl relativo (que no inicie con barra doble) y asocia
 * el propósito ENTRAR o VINCULAR leyendo la cookie efímera BT_GOOGLE_INICIO.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public class GoogleOAuth2AuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

    private final DefaultOAuth2AuthorizationRequestResolver delegado;
    private final CookiesGoogle cookies;

    /**
     * Construye el resolutor delegando en el resolvedor predeterminado con PKCE activado.
     * @param clientRegistrationRepository repositorio de registros de clientes OAuth2
     * @param cookies gestor de cookies para consultar BT_GOOGLE_INICIO
     */
    public GoogleOAuth2AuthorizationRequestResolver(ClientRegistrationRepository clientRegistrationRepository,
            CookiesGoogle cookies) {
        this.delegado = new DefaultOAuth2AuthorizationRequestResolver(
                Objects.requireNonNull(clientRegistrationRepository, "clientRegistrationRepository"),
                "/oauth2/authorization");
        this.delegado.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
        this.cookies = Objects.requireNonNull(cookies, "cookies");
    }

    /**
     * Resuelve la petición de autorización a partir de la solicitud HTTP.
     * @param request solicitud HTTP actual
     * @return petición de autorización personalizada con returnUrl y propósito o null si no coincide la ruta
     */
    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        OAuth2AuthorizationRequest peticion = delegado.resolve(request);
        return personalizar(peticion, request);
    }

    /**
     * Resuelve la petición para un identificador de registro explícito.
     * @param request solicitud HTTP actual
     * @param clientRegistrationId identificador del registro (google)
     * @return petición de autorización personalizada o null
     */
    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
        OAuth2AuthorizationRequest peticion = delegado.resolve(request, clientRegistrationId);
        return personalizar(peticion, request);
    }

    private OAuth2AuthorizationRequest personalizar(OAuth2AuthorizationRequest peticion, HttpServletRequest request) {
        if (peticion == null) return null;

        String returnUrl = request.getParameter("returnUrl");
        if (returnUrl != null && (!returnUrl.startsWith("/") || returnUrl.startsWith("//")
                || returnUrl.contains("\r") || returnUrl.contains("\n"))) {
            returnUrl = null;
        }

        InicioVinculacionEstado inicio = cookies.leerInicioVinculacion(request);

        Map<String, Object> atributos = new LinkedHashMap<>(peticion.getAttributes());
        if (returnUrl != null) {
            atributos.put("returnUrl", returnUrl);
        }
        if (inicio != null && "VINCULAR".equals(inicio.proposito())) {
            atributos.put("proposito", "VINCULAR");
            atributos.put("usuarioId", inicio.usuarioId());
            atributos.put("tokenVersion", inicio.tokenVersion());
        } else {
            atributos.put("proposito", "ENTRAR");
        }

        return OAuth2AuthorizationRequest.from(peticion)
                .attributes(attrs -> attrs.putAll(atributos))
                .build();
    }
}
