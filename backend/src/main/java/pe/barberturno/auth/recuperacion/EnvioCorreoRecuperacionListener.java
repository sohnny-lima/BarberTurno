package pe.barberturno.auth.recuperacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Agenda la entrega fuera de la transacción que creó el token y después de su commit.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
public class EnvioCorreoRecuperacionListener {
    private static final Logger LOG = LoggerFactory.getLogger(EnvioCorreoRecuperacionListener.class);
    private final EnvioCorreo envio;
    private final CorreoPropiedades propiedades;
    private final TaskExecutor executor;

    /**
     * Recibe el transporte elegido por configuración y el origen explícito de los enlaces.
     * @param envio adaptador único del correo
     * @param propiedades URL pública que nunca se deriva de la petición
     * @param executor cola propia de las entregas posteriores al commit, separada de las solicitudes
     */
    public EnvioCorreoRecuperacionListener(EnvioCorreo envio, CorreoPropiedades propiedades,
            @Qualifier("recuperacionExecutor") TaskExecutor executor) {
        this.envio = envio;
        this.propiedades = propiedades;
        this.executor = executor;
    }

    /**
     * Envía fuera de la petición, tras confirmar los datos y sin registrar información sensible.
     * @param evento destinatario y token efímero publicado por el servicio
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void enviar(EnvioRecuperacionEvent evento) {
        try {
            executor.execute(() -> entregar(evento));
        } catch (RuntimeException excepcion) {
            LOG.warn("No se pudo programar un correo de recuperación.");
        }
    }

    private void entregar(EnvioRecuperacionEvent evento) {
        try {
            String base = propiedades.urlPublica() == null ? "" : propiedades.urlPublica().replaceAll("/+$", "");
            String enlace = base + "/restablecer#" + evento.token();
            String marca = pe.barberturno.common.config.Marca.NOMBRE;
            envio.enviar(evento.destinatario(), marca + " · Enlace para crear una contraseña nueva",
                    "Para crear una contraseña nueva en " + marca + ", abra este enlace:\n\n" + enlace
                            + "\n\nEl enlace vence en 30 minutos y solo se puede usar una vez.\n\n"
                            + marca + " · Tu barbería, en orden.");
        } catch (RuntimeException excepcion) {
            LOG.warn("No se pudo entregar un correo de recuperación.");
        }
    }
}
