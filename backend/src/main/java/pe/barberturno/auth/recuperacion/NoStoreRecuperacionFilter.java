package pe.barberturno.auth.recuperacion;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Deshabilita caché también en errores de validación y enlaces inválidos de recuperación.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class NoStoreRecuperacionFilter extends OncePerRequestFilter {
    /**
     * Crea el filtro sin estado de recuperación.
     */
    public NoStoreRecuperacionFilter() {
    }

    /**
     * Añade no-store a todas las respuestas del recurso, incluidas las producidas por filtros o errores.
     * @param request petición servlet actual
     * @param response respuesta HTTP que recibirá la directiva de caché
     * @param chain filtros restantes de Spring Security y MVC
     * @throws ServletException si la cadena no puede procesar la petición
     * @throws IOException si falla la lectura o escritura de la respuesta
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        if (request.getRequestURI().substring(request.getContextPath().length())
                .startsWith("/api/auth/recuperacion")) {
            response.setHeader("Cache-Control", "no-store");
        }
        chain.doFilter(request, response);
    }
}
