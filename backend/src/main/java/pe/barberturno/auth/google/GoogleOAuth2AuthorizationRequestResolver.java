package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pe.barberturno.auth.google.dto.InicioVinculacionEstado;

/**
 * Resolutor personalizado para peticiones de autorización OAuth2 de Google con PKCE (V2-DA-126).
 * Valida y preserva el parámetro returnUrl relativo (que no inicie con barra doble) y asocia
 * el propósito ENTRAR o VINCULAR leyendo la cookie efímera BT_GOOGLE_INICIO.
 * Consume la cookie {@code BT_GOOGLE_INICIO} tras una lectura válida marcando la petición para su
 * borrado en la respuesta servlet al guardar la autorización o emitiendo su expiración inmediata si
 * el contexto web está disponible.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.1
 */
public class GoogleOAuth2AuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

    /**
     * Atributo de la solicitud servlet que señala que una cookie {@code BT_GOOGLE_INICIO} válida
     * fue leída y debe consumirse (borrarse) en la respuesta HTTP al persistir la petición.
     */
    public static final String ATRIBUTO_CONSUMIR_INICIO = "BT_CONSUMIR_INICIO";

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
            consumirInicio(request);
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

    private void consumirInicio(HttpServletRequest request) {
        request.setAttribute(ATRIBUTO_CONSUMIR_INICIO, Boolean.TRUE);
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sra) {
                HttpServletResponse resp = sra.getResponse();
                if (resp != null) {
                    cookies.borrarInicioVinculacion(resp);
                }
            }
        } catch (Exception ignored) {
            // El borrado en respuesta se asegura en saveAuthorizationRequest
        }
    }
}
