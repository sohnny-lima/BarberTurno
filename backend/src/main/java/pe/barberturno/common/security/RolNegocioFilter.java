package pe.barberturno.common.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.tenancy.ContextoNegocio;
import pe.barberturno.common.tenancy.DirectorioNegocios;
import pe.barberturno.billing.PoliticaPlan;

/**
 * Aplica V2-DA-34 a las operaciones protegidas, tras revalidar la sesión en el negocio de la ruta.
 * La sesión local y el alta propia están disponibles sin pertenencia previa; las lecturas públicas
 * conservan su acceso. Los permisos de cada rol siguen en la única SecurityConfig y en los servicios.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class RolNegocioFilter extends OncePerRequestFilter {
    private final ContextoNegocio contexto;
    private final RespuestaSeguridad errores;
    private final DirectorioNegocios directorio;
    private final PoliticaPlan politicaPlan;

    /**
     * Recibe el mismo ámbito que fijó el resolutor y el escritor común RFC 9457.
     * @param contexto ámbito de la petición, nunca elegido por el JWT o una cabecera
     * @param errores salida pública sin trazas
     * @param directorio revalidación del estado administrativo sin caché
     * @param politicaPlan estado operativo de la suscripción
     */
    public RolNegocioFilter(ContextoNegocio contexto, RespuestaSeguridad errores, DirectorioNegocios directorio,
            PoliticaPlan politicaPlan) {
        this.contexto = contexto; this.errores = errores; this.directorio = directorio;
        this.politicaPlan = politicaPlan;
    }

    /**
     * Deniega a una identidad válida sin papel local (404 para suscripción ajena), sin confundirla con una sesión inválida.
     * La ruta exacta de vínculo profesional delega el 404 de perfil y membresía al servicio (V2-DA-106).
     * Tras CSRF y autenticación impide toda escritura de negocio suspendido (409) bajo su ruta canónica.
     * @param request solicitud normalizada por el resolutor
     * @param response respuesta que recibe PROHIBIDO cuando corresponde
     * @param chain autorización por rol y controles de recurso del resto de la aplicación
     * @throws ServletException si falla el procesamiento posterior
     * @throws IOException si falla la salida HTTP
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        boolean publica = "GET".equals(request.getMethod()) && (ruta.equals("/api/servicios")
                || ruta.equals("/api/barberos") || ruta.equals("/api/negocio") || ruta.equals("/api/disponibilidad") || ruta.equals("/api/sesion")
                // Quien tiene cuenta pero aún no es cliente aquí también ve las fotos al elegir profesional.
                || ruta.matches("/api/barberos/[0-9]+/foto"));
        boolean altaPropia = "POST".equals(request.getMethod()) && (ruta.equals("/api/clientes/alta")
                || ruta.equals("/api/registro") || ruta.equals("/api/registro-negocio"));
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (contexto.negocioActual().isPresent() && !publica && !altaPropia && autenticacion != null
                && autenticacion.getPrincipal() instanceof UsuarioAutenticado usuario && usuario.rol() == null
                && !ruta.equals("/api/whatsapp/vinculo-profesional")) {
            if (ruta.equals("/api/suscripcion") || ruta.equals("/api/suscripcion/cancelacion")) {
                errores.escribir(request, response, ErrorCodigo.NO_ENCONTRADO,
                        "No se encontró la suscripción del negocio.");
                return;
            }
            errores.escribir(request, response, ErrorCodigo.PROHIBIDO, "No tiene permiso para realizar esta acción.");
            return;
        }
        if (contexto.negocioActual().isPresent() && !java.util.Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(request.getMethod())
                && directorio.suspendido(contexto.negocioActual().getAsLong())) {
            errores.escribir(request, response, ErrorCodigo.NEGOCIO_SUSPENDIDO,
                    "El negocio está suspendido y solo admite lecturas del personal.");
            return;
        }
        boolean excepcionSuscripcion = "POST".equals(request.getMethod())
                && (ruta.matches("/api/reservas/[^/]+/cancelacion")
                        || ruta.equals("/api/equipo/salida")
                        || ruta.equals("/api/suscripcion/cancelacion"));
        if (contexto.negocioActual().isPresent()
                && !java.util.Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(request.getMethod())
                && !excepcionSuscripcion
                && !politicaPlan.operativa(contexto.negocioActual().getAsLong())) {
            errores.escribir(request, response, ErrorCodigo.SUSCRIPCION_VENCIDA,
                    "La suscripción venció; solo se permiten lecturas y las acciones de salida autorizadas.");
            return;
        }
        chain.doFilter(request, response);
    }
}
