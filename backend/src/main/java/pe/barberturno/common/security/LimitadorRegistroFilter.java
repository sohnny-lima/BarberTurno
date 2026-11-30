package pe.barberturno.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro de seguridad que aplica las capas por dirección IP y global del limitador de intentos
 * de registro antes de la autenticación y después de {@code ResolutorNegocio} (V2-DA-155 y V2-DA-156).
 * Solo intercepta peticiones {@code POST} dirigidas a las rutas de alta de cuentas o negocios;
 * el inicio de sesión y la recuperación de acceso no se ven afectados.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class LimitadorRegistroFilter extends OncePerRequestFilter {

    private final LimitadorRegistro limitador;
    private final RespuestaSeguridad errores;

    /**
     * Construye el filtro con el limitador compartido y el emisor de errores RFC 9457.
     *
     * @param limitador componente de conteo por ventanas fijas
     * @param errores escritor de respuestas {@code application/problem+json}
     */
    public LimitadorRegistroFilter(LimitadorRegistro limitador, RespuestaSeguridad errores) {
        this.limitador = Objects.requireNonNull(limitador, "limitador");
        this.errores = Objects.requireNonNull(errores, "errores");
    }

    /**
     * Evalúa los límites por IP y global en las rutas de registro antes de continuar con la cadena.
     * Si se supera cualquiera de las dos capas, responde inmediatamente con HTTP 429, cabecera
     * {@code Retry-After} en segundos y cuerpo RFC 9457 sin alcanzar la autenticación ni los servicios.
     *
     * @param request solicitud HTTP ya normalizada por el resolutor de negocio
     * @param response respuesta HTTP donde se escribe el problema 429 si corresponde
     * @param filterChain resto de la cadena de filtros de seguridad y MVC
     * @throws ServletException si falla un filtro posterior
     * @throws IOException si falla la escritura de la respuesta HTTP
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if ("POST".equalsIgnoreCase(request.getMethod()) && esRutaRegistro( obtenerRuta(request))) {
            try {
                // El tope global va primero: si está agotado no se reserva ninguna clave de IP (revisión Codex 178-1).
                limitador.comprobarGlobal();
                limitador.comprobarIp(request.getRemoteAddr());
            } catch (LimiteRegistroException rechazo) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(rechazo.segundosEspera()));
                errores.escribir(request, response, rechazo.codigo(), rechazo.getMessage());
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private static String obtenerRuta(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (servletPath != null && !servletPath.isEmpty()) {
            return servletPath;
        }
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        return contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length())
                : uri;
    }

    private static boolean esRutaRegistro(String ruta) {
        if (ruta == null) {
            return false;
        }
        return "/api/registro".equals(ruta)
                || "/api/registro/google".equals(ruta)
                || "/api/registro-negocio".equals(ruta)
                || "/api/mis-negocios".equals(ruta)
                || ruta.matches("/api/invitaciones/[^/]+/registro")
                || ruta.matches("/api/n/[^/]+/registro(/google)?");
    }
}
