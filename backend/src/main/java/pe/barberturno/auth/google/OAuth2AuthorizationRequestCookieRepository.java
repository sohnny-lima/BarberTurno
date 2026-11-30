package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import pe.barberturno.auth.google.dto.SolicitudOAuthEstado;

/**
 * Persiste la petición de autorización OAuth2 en la cookie firmada BT_OAUTH (V2-DA-126).
 * Al ser la API STATELESS, sustituye la sesión HTTP de Servlet. Conserva state, nonce, PKCE,
 * returnUrl y propósito en JSON firmado con HMAC-SHA256 y garantiza un solo uso.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class OAuth2AuthorizationRequestCookieRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    /** Atributo de la solicitud donde se preserva la petición al remover la cookie para los manejadores. */
    public static final String ATRIBUTO_PETICION_OAUTH = "BT_OAUTH_REQ";

    private final CookiesGoogle cookies;
    private final Clock clock;

    /**
     * Construye el repositorio inyectando el gestor de cookies firmadas y el reloj.
     * @param cookies gestor de cookies de Google
     * @param clock reloj para calcular la expiración de 5 minutos
     */
    public OAuth2AuthorizationRequestCookieRepository(CookiesGoogle cookies, Clock clock) {
        this.cookies = Objects.requireNonNull(cookies, "cookies");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Carga la petición de autorización OAuth2 desde la cookie BT_OAUTH verificando firma y vigencia.
     * @param request solicitud HTTP entrante
     * @return petición reconstruida con state y PKCE o null si falta o expiró
     */
    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        SolicitudOAuthEstado estado = cookies.leerSolicitudOAuth(request);
        if (estado == null) return null;
        return reconstruir(estado);
    }

    /**
     * Guarda la petición de autorización en la cookie BT_OAUTH o la borra si es nula.
     * Si la petición corresponde a una vinculación o se señaló consumo de inicio, emite la eliminación
     * de {@code BT_GOOGLE_INICIO} mediante {@link CookiesGoogle#borrarInicioVinculacion(HttpServletResponse)}.
     * @param authorizationRequest petición a persistir
     * @param request solicitud servlet
     * @param response salida que recibe Set-Cookie
     */
    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request, HttpServletResponse response) {
        if (authorizationRequest == null) {
            cookies.borrarSolicitudOAuth(response);
            if (Boolean.TRUE.equals(request.getAttribute(GoogleOAuth2AuthorizationRequestResolver.ATRIBUTO_CONSUMIR_INICIO))) {
                cookies.borrarInicioVinculacion(response);
            }
            return;
        }
        long exp = clock.instant().plus(Duration.ofMinutes(5)).getEpochSecond();
        SolicitudOAuthEstado estado = new SolicitudOAuthEstado(
                authorizationRequest.getAuthorizationUri(),
                authorizationRequest.getClientId(),
                authorizationRequest.getRedirectUri(),
                authorizationRequest.getScopes(),
                authorizationRequest.getState(),
                authorizationRequest.getAdditionalParameters(),
                authorizationRequest.getAttributes(),
                exp
        );
        cookies.guardarSolicitudOAuth(estado, response);
        if (Boolean.TRUE.equals(request.getAttribute(GoogleOAuth2AuthorizationRequestResolver.ATRIBUTO_CONSUMIR_INICIO))
                || (authorizationRequest.getAttributes() != null
                && "VINCULAR".equals(authorizationRequest.getAttributes().get("proposito")))) {
            cookies.borrarInicioVinculacion(response);
        }
    }

    /**
     * Carga la petición, la elimina de la respuesta garantizando un solo uso y la cachea como atributo de request.
     * @param request solicitud servlet
     * @param response salida servlet donde se expira la cookie
     * @return petición cargada o null
     */
    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
            HttpServletResponse response) {
        OAuth2AuthorizationRequest peticion = loadAuthorizationRequest(request);
        if (peticion != null) {
            request.setAttribute(ATRIBUTO_PETICION_OAUTH, peticion);
        }
        cookies.borrarSolicitudOAuth(response);
        return peticion;
    }

    private OAuth2AuthorizationRequest reconstruir(SolicitudOAuthEstado estado) {
        OAuth2AuthorizationRequest.Builder builder = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(estado.authorizationUri())
                .clientId(estado.clientId())
                .redirectUri(estado.redirectUri())
                .scopes(estado.scopes())
                .state(estado.state());
        if (estado.additionalParameters() != null) {
            builder.additionalParameters(estado.additionalParameters());
        }
        if (estado.attributes() != null) {
            builder.attributes(estado.attributes());
        }
        return builder.build();
    }
}
