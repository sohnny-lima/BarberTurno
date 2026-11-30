package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import pe.barberturno.auth.EmisorSesion;
import pe.barberturno.auth.google.dto.ResultadoCallbackGoogle;

/**
 * Manejador de éxito de Google OAuth2 que coordina los casos A, B, C y D de V2-DA-128.
 * No accede directamente a la base de datos: delega la decisión en el servicio transaccional
 * {@link GoogleAuthService}, emite las cookies firmadas de sesión o de pendiente y redirige
 * a la SPA en {@code /acceso/google?resultado=...}.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 1.1
 */
@Component
public class GoogleOAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleOAuth2SuccessHandler.class);

    private final GoogleAuthService googleAuthService;
    private final EmisorSesion emisorSesion;
    private final CookiesGoogle cookies;
    private final Clock clock;

    /**
     * Construye el manejador de éxito inyectando el servicio transaccional y emisores de sesión y cookies.
     * @param googleAuthService servicio transaccional de autenticación y vinculación de Google
     * @param emisorSesion emisor compartido de BT_SESION y XSRF-TOKEN
     * @param cookies gestor de cookies firmadas
     * @param clock reloj para marcas temporales y expiraciones
     */
    public GoogleOAuth2SuccessHandler(GoogleAuthService googleAuthService,
            EmisorSesion emisorSesion, CookiesGoogle cookies, Clock clock) {
        this.googleAuthService = Objects.requireNonNull(googleAuthService, "googleAuthService");
        this.emisorSesion = Objects.requireNonNull(emisorSesion, "emisorSesion");
        this.cookies = Objects.requireNonNull(cookies, "cookies");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Procesa el retorno exitoso de Google identificando los casos A, B, C o D.
     * @param request solicitud servlet que contiene los atributos de la petición
     * @param response salida servlet donde se configuran cookies y redirección
     * @param authentication autenticación OIDC provista por Spring Security
     * @throws IOException si ocurre un fallo al redirigir la respuesta
     */
    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
        String sub = oauth2User.getAttribute("sub");
        String email = oauth2User.getAttribute("email");
        boolean emailVerified = Boolean.TRUE.equals(oauth2User.getAttribute("email_verified"));
        String name = oauth2User.getAttribute("name");

        OAuth2AuthorizationRequest authReq = (OAuth2AuthorizationRequest) request
                .getAttribute(OAuth2AuthorizationRequestCookieRepository.ATRIBUTO_PETICION_OAUTH);

        String returnUrl = null;
        String proposito = "ENTRAR";
        Long usuarioId = null;
        Integer tokenVersion = null;

        if (authReq != null && authReq.getAttributes() != null) {
            Object ret = authReq.getAttributes().get("returnUrl");
            if (ret instanceof String r && !r.isBlank()) returnUrl = r;
            Object prop = authReq.getAttributes().get("proposito");
            if (prop instanceof String p) proposito = p;
            Object uId = authReq.getAttributes().get("usuarioId");
            if (uId instanceof Number n) usuarioId = n.longValue();
            Object tv = authReq.getAttributes().get("tokenVersion");
            if (tv instanceof Number n) tokenVersion = n.intValue();
        }

        ResultadoCallbackGoogle resultado = googleAuthService.procesarCallback(
                sub, email, emailVerified, name, proposito, usuarioId, tokenVersion);

        if (resultado.pendiente() != null) {
            cookies.emitirPendiente(resultado.pendiente(), response);
        }

        if ("ok".equals(resultado.resultado()) && resultado.usuario() != null) {
            emisorSesion.emitirSesion(resultado.usuario(), request, response);
        }

        redirigir(response, resultado.resultado(), returnUrl);
    }

    private void redirigir(HttpServletResponse response, String resultado, String returnUrl) throws IOException {
        String url = "/acceso/google?resultado=" + resultado;
        if (returnUrl != null && !returnUrl.isBlank()) {
            url += "&returnUrl=" + URLEncoder.encode(returnUrl, StandardCharsets.UTF_8);
        }
        response.sendRedirect(url);
    }
}
