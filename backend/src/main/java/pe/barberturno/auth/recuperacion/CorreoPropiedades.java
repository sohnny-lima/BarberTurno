package pe.barberturno.auth.recuperacion;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración pública y local del envío de enlaces de recuperación.
 * @param urlPublica origen explícito de los enlaces; nunca procede de la petición entrante
 * @param buzonLocal directorio opcional para mensajes de desarrollo y pruebas
 * @param remitente dirección verificada que utilizará el transporte SMTP
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@ConfigurationProperties("barberturno.correo")
public record CorreoPropiedades(String urlPublica, String buzonLocal, String remitente) {
}
