package pe.barberturno.auth.google;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import pe.barberturno.auth.google.dto.InicioVinculacionEstado;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.auth.google.dto.SolicitudOAuthEstado;

/**
 * Centraliza la emisión, lectura, firma HMAC-SHA256 y eliminación de cookies OAuth2 (V2-DA-126 y V2-DA-128).
 * Administra BT_OAUTH (5 min), BT_GOOGLE_INICIO (5 min) y BT_GOOGLE_PENDIENTE (10 min).
 * Todas las cookies son HttpOnly, SameSite=Lax, Secure según perfil y de un solo uso.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
public class CookiesGoogle {

    /** Nombre de la cookie para la petición de autorización OAuth2. */
    public static final String COOKIE_OAUTH = "BT_OAUTH";
    /** Nombre de la cookie efímera para iniciar vinculación desde sesión. */
    public static final String COOKIE_INICIO = "BT_GOOGLE_INICIO";
    /** Nombre de la cookie para el estado pendiente tras el callback. */
    public static final String COOKIE_PENDIENTE = "BT_GOOGLE_PENDIENTE";

    private final SecretKey claveJwt;
    private final boolean secure;
    private final Clock clock;
    private final JsonMapper mapper;

    /**
     * Construye el gestor de cookies de Google inyectando clave JWT y reloj.
     * @param claveJwt clave HmacSHA256 compartida para firmar el contenido
     * @param secure configuración de transporte seguro según perfil
     * @param clock reloj para validar expiración estricta
     */
    public CookiesGoogle(SecretKey claveJwt,
            @Value("${barberturno.seguridad.cookie-secure:false}") boolean secure,
            Clock clock) {
        this.claveJwt = Objects.requireNonNull(claveJwt, "claveJwt");
        this.secure = secure;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.mapper = JsonMapper.builder().build();
    }

    /**
     * Emite la cookie BT_OAUTH con el estado firmado de la solicitud de autorización.
     * @param estado estado completo a persistir en cookie
     * @param response salida HTTP que recibe Set-Cookie
     */
    public void guardarSolicitudOAuth(SolicitudOAuthEstado estado, HttpServletResponse response) {
        emitir(COOKIE_OAUTH, firmar(estado), Duration.ofMinutes(5), response);
    }

    /**
     * Lee y valida la firma y vigencia de la cookie BT_OAUTH.
     * @param request solicitud HTTP actual
     * @return estado deserializado o null si falta, está expirado o fue manipulado
     */
    public SolicitudOAuthEstado leerSolicitudOAuth(HttpServletRequest request) {
        SolicitudOAuthEstado estado = verificarYExtraer(leerValorCookie(request, COOKIE_OAUTH), SolicitudOAuthEstado.class);
        if (estado == null || clock.instant().getEpochSecond() > estado.exp()) {
            return null;
        }
        return estado;
    }

    /**
     * Borra la cookie BT_OAUTH de la respuesta.
     * @param response salida HTTP que recibe Set-Cookie vacía
     */
    public void borrarSolicitudOAuth(HttpServletResponse response) {
        borrar(COOKIE_OAUTH, response);
    }

    /**
     * Emite la cookie efímera BT_GOOGLE_INICIO previa a redirigir a Google en caso de vinculación.
     * @param usuarioId identificador del usuario autenticado
     * @param tokenVersion versión vigente de la sesión
     * @param response salida HTTP que recibe Set-Cookie
     */
    public void emitirInicioVinculacion(long usuarioId, int tokenVersion, HttpServletResponse response) {
        long exp = clock.instant().plus(Duration.ofMinutes(5)).getEpochSecond();
        InicioVinculacionEstado estado = new InicioVinculacionEstado("VINCULAR", usuarioId, tokenVersion, exp);
        emitir(COOKIE_INICIO, firmar(estado), Duration.ofMinutes(5), response);
    }

    /**
     * Lee y valida la cookie BT_GOOGLE_INICIO.
     * @param request solicitud HTTP actual
     * @return estado de inicio de vinculación o null si no existe o expiró
     */
    public InicioVinculacionEstado leerInicioVinculacion(HttpServletRequest request) {
        InicioVinculacionEstado estado = verificarYExtraer(leerValorCookie(request, COOKIE_INICIO), InicioVinculacionEstado.class);
        if (estado == null || clock.instant().getEpochSecond() > estado.exp()) {
            return null;
        }
        return estado;
    }

    /**
     * Borra la cookie BT_GOOGLE_INICIO de la respuesta.
     * @param response salida HTTP que recibe Set-Cookie vacía
     */
    public void borrarInicioVinculacion(HttpServletResponse response) {
        borrar(COOKIE_INICIO, response);
    }

    /**
     * Emite la cookie BT_GOOGLE_PENDIENTE con una duración de 10 minutos.
     * @param estado datos pendientes de registro o vinculación
     * @param response salida HTTP que recibe Set-Cookie
     */
    public void emitirPendiente(PendienteGoogleEstado estado, HttpServletResponse response) {
        emitir(COOKIE_PENDIENTE, firmar(estado), Duration.ofMinutes(10), response);
    }

    /**
     * Lee y valida la cookie BT_GOOGLE_PENDIENTE sin eliminarla (para visualización en formulario).
     * @param request solicitud HTTP actual
     * @return estado pendiente o null si falta, está expirado o manipulado
     */
    public PendienteGoogleEstado leerPendiente(HttpServletRequest request) {
        PendienteGoogleEstado estado = verificarYExtraer(leerValorCookie(request, COOKIE_PENDIENTE), PendienteGoogleEstado.class);
        if (estado == null || clock.instant().getEpochSecond() > estado.exp()) {
            return null;
        }
        return estado;
    }

    /**
     * Lee la cookie BT_GOOGLE_PENDIENTE y la elimina de la respuesta garantizando un solo uso.
     * @param request solicitud HTTP actual
     * @param response salida HTTP que recibe Set-Cookie de eliminación
     * @return estado pendiente consumido o null
     */
    public PendienteGoogleEstado consumirPendiente(HttpServletRequest request, HttpServletResponse response) {
        PendienteGoogleEstado estado = leerPendiente(request);
        borrar(COOKIE_PENDIENTE, response);
        return estado;
    }

    /**
     * Borra la cookie BT_GOOGLE_PENDIENTE de la respuesta.
     * @param response salida HTTP que recibe Set-Cookie vacía
     */
    public void borrarPendiente(HttpServletResponse response) {
        borrar(COOKIE_PENDIENTE, response);
    }

    private void emitir(String nombre, String payloadFirmado, Duration vigencia, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(nombre, payloadFirmado)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(vigencia)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void borrar(String nombre, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(nombre, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String leerValorCookie(HttpServletRequest request, String nombre) {
        if (request.getCookies() == null) return null;
        String valor = null;
        for (Cookie c : request.getCookies()) {
            if (nombre.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                if (valor != null) return null;
                valor = c.getValue();
            }
        }
        return valor;
    }

    private String firmar(Object objeto) {
        try {
            byte[] jsonBytes = mapper.writeValueAsBytes(objeto);
            String payloadB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(jsonBytes);
            byte[] firmaBytes = calcularHmac(payloadB64.getBytes(StandardCharsets.US_ASCII));
            String firmaB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(firmaBytes);
            return payloadB64 + "." + firmaB64;
        } catch (Exception e) {
            throw new IllegalStateException("Error al serializar y firmar cookie", e);
        }
    }

    private <T> T verificarYExtraer(String valorCookie, Class<T> clase) {
        if (valorCookie == null || valorCookie.isBlank()) return null;
        int punto = valorCookie.indexOf('.');
        if (punto <= 0 || punto == valorCookie.length() - 1) return null;
        String payloadB64 = valorCookie.substring(0, punto);
        String firmaB64 = valorCookie.substring(punto + 1);
        byte[] firmaEsperada = calcularHmac(payloadB64.getBytes(StandardCharsets.US_ASCII));
        byte[] firmaRecibida;
        try {
            firmaRecibida = Base64.getUrlDecoder().decode(firmaB64);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (!MessageDigest.isEqual(firmaEsperada, firmaRecibida)) {
            return null;
        }
        try {
            byte[] jsonBytes = Base64.getUrlDecoder().decode(payloadB64);
            return mapper.readValue(jsonBytes, clase);
        } catch (Exception e) {
            return null;
        }
    }

    private byte[] calcularHmac(byte[] datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(claveJwt);
            return mac.doFinal(datos);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Error al calcular HMAC-SHA256", e);
        }
    }
}
