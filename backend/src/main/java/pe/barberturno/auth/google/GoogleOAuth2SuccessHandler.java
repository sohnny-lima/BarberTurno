package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import pe.barberturno.auth.EmisorSesion;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.IdentidadExternaRepository;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Manejador de éxito de Google OAuth2 que implementa los casos A, B, C y D de V2-DA-128.
 * Nunca devuelve JSON: redirige a la SPA en /acceso/google?resultado=... y emite la sesión
 * o la cookie firmada BT_GOOGLE_PENDIENTE de un solo uso.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class GoogleOAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleOAuth2SuccessHandler.class);

    private final IdentidadExternaRepository identidades;
    private final UsuarioRepository usuarios;
    private final EmisorSesion emisorSesion;
    private final CookiesGoogle cookies;
    private final Clock clock;

    /**
     * Construye el manejador de éxito inyectando repositorios y emisores de sesión y cookies.
     * @param identidades repositorio de identidades federadas
     * @param usuarios repositorio de identidades locales
     * @param emisorSesion emisor compartido de BT_SESION y XSRF-TOKEN
     * @param cookies gestor de cookies firmadas
     * @param clock reloj para marcas temporales y expiraciones
     */
    public GoogleOAuth2SuccessHandler(IdentidadExternaRepository identidades,
            UsuarioRepository usuarios, EmisorSesion emisorSesion,
            CookiesGoogle cookies, Clock clock) {
        this.identidades = Objects.requireNonNull(identidades, "identidades");
        this.usuarios = Objects.requireNonNull(usuarios, "usuarios");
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

        if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
            LOG.warn("Retorno de Google sin sujeto o correo.");
            redirigir(response, "error", returnUrl);
            return;
        }

        // Caso D: propósito VINCULAR con sesión activa
        if ("VINCULAR".equals(proposito)) {
            long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
            PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                    "VINCULAR_SESION", sub, email.toLowerCase(Locale.ROOT),
                    name != null ? name : "", usuarioId, tokenVersion, exp);
            cookies.emitirPendiente(pendiente, response);
            LOG.info("Flujo Google D iniciado para usuario id={}.", usuarioId);
            redirigir(response, "confirmar-vinculo", returnUrl);
            return;
        }

        // Casos A, B y C
        Optional<IdentidadExterna> optIdentidad = identidades.findByProveedorAndSujeto("GOOGLE", sub);

        // Caso A: sub vinculado a una cuenta activa
        if (optIdentidad.isPresent()) {
            IdentidadExterna identidad = optIdentidad.get();
            Usuario usuario = identidad.getUsuario();
            if (!usuario.isActivo() || usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
                LOG.warn("Acceso Google fallido para usuario id={}: inactivo o ADMIN_PLATAFORMA.", usuario.getId());
                redirigir(response, "error", returnUrl);
                return;
            }
            identidad.registrarUso(clock.instant());
            identidades.save(identidad);
            emisorSesion.emitirSesion(usuario, request, response);
            LOG.info("Acceso Google exitoso para usuario id={}.", usuario.getId());
            redirigir(response, "ok", returnUrl);
            return;
        }

        String correoNorm = email.toLowerCase(Locale.ROOT);
        Optional<Usuario> optUsuario = usuarios.findByCorreo(correoNorm);

        // Caso C: sub nuevo con cuenta existente con el mismo correo
        if (optUsuario.isPresent()) {
            if (!emailVerified) {
                LOG.warn("Acceso Google rechazado: correo no verificado.");
                redirigir(response, "error", returnUrl);
                return;
            }
            long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
            PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                    "VINCULAR_CONTRASENA", sub, correoNorm, name != null ? name : "",
                    null, null, exp);
            cookies.emitirPendiente(pendiente, response);
            LOG.info("Flujo Google C iniciado para cuenta existente.");
            redirigir(response, "vincular", returnUrl);
            return;
        }

        // Caso B: sub nuevo y ninguna cuenta con ese correo
        if (!emailVerified) {
            LOG.warn("Acceso Google rechazado: correo no verificado.");
            redirigir(response, "error", returnUrl);
            return;
        }
        long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                "REGISTRO", sub, correoNorm, name != null ? name : "",
                null, null, exp);
        cookies.emitirPendiente(pendiente, response);
        LOG.info("Flujo Google B iniciado para registro nuevo.");
        redirigir(response, "completar", returnUrl);
    }

    private void redirigir(HttpServletResponse response, String resultado, String returnUrl) throws IOException {
        String url = "/acceso/google?resultado=" + resultado;
        if (returnUrl != null && !returnUrl.isBlank()) {
            url += "&returnUrl=" + URLEncoder.encode(returnUrl, StandardCharsets.UTF_8);
        }
        response.sendRedirect(url);
    }
}
