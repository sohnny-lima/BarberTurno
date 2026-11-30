package pe.barberturno.auth.recuperacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Transporte nulo que avisa de forma genérica cuando no hay salida de correo configurada.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public class CorreoNoConfigurado implements EnvioCorreo {
    private static final Logger LOG = LoggerFactory.getLogger(CorreoNoConfigurado.class);

    /**
     * Crea el adaptador sin credenciales ni datos de destinatario.
     */
    public CorreoNoConfigurado() {
    }

    /**
     * Registra un aviso genérico sin incluir el correo, el token ni su hash.
     * @param destinatario dirección que no se registra ni se utiliza
     * @param asunto asunto que no se registra ni se utiliza
     * @param texto contenido que no se registra ni se utiliza
     */
    @Override
    public void enviar(String destinatario, String asunto, String texto) {
        LOG.warn("Recuperación solicitada, pero no hay correo configurado.");
    }

    /**
     * Sin proveedor de correo no se ofrece la recuperación en la interfaz.
     * @return siempre {@code false}
     */
    @Override
    public boolean disponible() {
        return false;
    }
}
