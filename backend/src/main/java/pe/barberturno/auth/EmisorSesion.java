package pe.barberturno.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Component;
import pe.barberturno.common.security.CookieSesion;
import pe.barberturno.users.Usuario;

/**
 * Emite la sesión en cookie BT_SESION y renueva el token CSRF XSRF-TOKEN en respuestas servlet (V2-DA-126).
 * Comparte la lógica centralizada de emisión entre login tradicional, registro de negocio y Google.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class EmisorSesion {

    private final JwtService jwt;
    private final CookieSesion cookies;
    private final CsrfTokenRepository csrf;

    /**
     * Construye el emisor de sesión inyectando los servicios de token y cookies.
     * @param jwt servicio no nulo que emite sesiones firmadas
     * @param cookies política compartida de emisión y borrado de BT_SESION
     * @param csrf repositorio para emitir XSRF-TOKEN nuevo al cambiar la sesión
     */
    public EmisorSesion(JwtService jwt, CookieSesion cookies, CsrfTokenRepository csrf) {
        this.jwt = Objects.requireNonNull(jwt, "jwt");
        this.cookies = Objects.requireNonNull(cookies, "cookies");
        this.csrf = Objects.requireNonNull(csrf, "csrf");
    }

    /**
     * Emite la cookie BT_SESION y renueva explícitamente el token CSRF en la respuesta servlet.
     * @param usuario cuenta de usuario autenticada
     * @param peticion solicitud servlet actual
     * @param respuesta salida servlet que recibe ambas cookies
     */
    public void emitirSesion(Usuario usuario, HttpServletRequest peticion, HttpServletResponse respuesta) {
        respuesta.addHeader(HttpHeaders.SET_COOKIE, cookies.emitir(jwt.emitir(usuario)).toString());
        csrf.saveToken(csrf.generateToken(peticion), peticion, respuesta);
    }
}
