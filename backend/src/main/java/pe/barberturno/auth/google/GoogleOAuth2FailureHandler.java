package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

/**
 * Manejador de fallos de Google OAuth2 que redirige a la SPA conservando la selección (V2-DA-126).
 * Distingue cancelaciones de errores y preserva el returnUrl validado para retornar a la ruta de origen.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class GoogleOAuth2FailureHandler implements AuthenticationFailureHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleOAuth2FailureHandler.class);

    /**
     * Construye el manejador de fallos predeterminado.
     */
    public GoogleOAuth2FailureHandler() {
    }

    /**
     * Redirige hacia la SPA indicando resultado cancelado o error sin exponer detalles internos.
     * @param request solicitud servlet que contiene el error y la petición cacheada
     * @param response salida servlet donde se ejecuta la redirección
     * @param exception excepción de autenticación producida por la cadena de seguridad
     * @throws IOException si falla la redirección HTTP
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        String errorParam = request.getParameter("error");
        boolean cancelado = "access_denied".equalsIgnoreCase(errorParam)
                || (exception != null && exception.getMessage() != null
                && exception.getMessage().contains("access_denied"));

        String resultado = cancelado ? "cancelado" : "error";
        LOG.warn("Fallo o cancelación en autenticación Google: resultado={}.", resultado);

        OAuth2AuthorizationRequest authReq = (OAuth2AuthorizationRequest) request
                .getAttribute(OAuth2AuthorizationRequestCookieRepository.ATRIBUTO_PETICION_OAUTH);

        String returnUrl = null;
        if (authReq != null && authReq.getAttributes() != null) {
            Object ret = authReq.getAttributes().get("returnUrl");
            if (ret instanceof String r && !r.isBlank()) returnUrl = r;
        }

        String url = "/acceso/google?resultado=" + resultado;
        if (returnUrl != null && !returnUrl.isBlank()) {
            url += "&returnUrl=" + URLEncoder.encode(returnUrl, StandardCharsets.UTF_8);
        }
        response.sendRedirect(url);
    }
}
