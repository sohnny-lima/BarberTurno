package pe.barberturno.auth.recuperacion;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Rechaza configuraciones de correo inseguras o incompletas antes de aceptar peticiones.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
public class ValidacionCorreoProduccion {
    /**
     * Comprueba el transporte y el origen público al crear el contexto de la aplicación.
     * @param propiedades parámetros del buzón y del origen público
     * @param entorno perfiles que determinan las restricciones de producción
     * @param hostSmtp host SMTP configurado por entorno
     * @param usuarioSmtp usuario SMTP configurado por entorno; solo se comprueba si existe, nunca se registra
     * @param passwordSmtp contraseña SMTP configurada por entorno; solo se comprueba si existe, nunca se registra
     * @throws IllegalStateException si prod usa buzón local o SMTP carece de URL pública válida
     */
    public ValidacionCorreoProduccion(CorreoPropiedades propiedades, Environment entorno,
            @Value("${spring.mail.host:}") String hostSmtp,
            @Value("${spring.mail.username:}") String usuarioSmtp,
            @Value("${spring.mail.password:}") String passwordSmtp) {
        validar(propiedades, entorno.acceptsProfiles(Profiles.of("prod")),
                hostSmtp, usuarioSmtp, passwordSmtp);
    }

    static void validar(CorreoPropiedades propiedades, boolean produccion, String hostSmtp,
            String usuarioSmtp, String passwordSmtp) {
        String buzon = propiedades.buzonLocal();
        if (produccion && buzon != null && !buzon.isBlank()) {
            throw new IllegalStateException("El buzón local de recuperación no está permitido en prod.");
        }
        if (hostSmtp != null && !hostSmtp.isBlank()) {
            if (usuarioSmtp == null || usuarioSmtp.isBlank()
                    || passwordSmtp == null || passwordSmtp.isBlank()
                    || propiedades.remitente() == null || propiedades.remitente().isBlank()) {
                throw new IllegalStateException("La configuración SMTP de recuperación está incompleta.");
            }
            String url = propiedades.urlPublica();
            try {
                URI origen = URI.create(url == null ? "" : url);
                if (!origen.isAbsolute() || origen.getHost() == null
                        || !("http".equalsIgnoreCase(origen.getScheme())
                        || "https".equalsIgnoreCase(origen.getScheme()))) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException excepcion) {
                throw new IllegalStateException("Debe configurarse una URL pública válida para recuperación.");
            }
        }
    }
}
