package pe.barberturno.auth.recuperacion;

import jakarta.validation.Valid;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API pública de recuperación; las tres escrituras permanecen protegidas por CSRF.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
@RequestMapping("/api/auth/recuperacion")
public class RecuperacionAccesoController {
    private static final Logger LOG = LoggerFactory.getLogger(RecuperacionAccesoController.class);
    private final RecuperacionAccesoService servicio;
    private final TaskExecutor ejecutor;

    /**
     * Inyecta el servicio global y el ejecutor acotado que separa la búsqueda de cuenta de la respuesta HTTP.
     * @param servicio gestor transaccional de capacidades de un solo uso
     * @param ejecutor cola de trabajo para solicitudes de recuperación, compartida con la entrega posterior al commit
     */
    public RecuperacionAccesoController(RecuperacionAccesoService servicio,
            @Qualifier("recuperacionExecutor") TaskExecutor ejecutor) {
        this.servicio = servicio;
        this.ejecutor = ejecutor;
    }

    /**
     * Encola el correo normalizado y responde 202 sin esperar bloqueos ni distinguir cuentas existentes.
     * @param datos correo validado
     * @return estado 202 con cuerpo vacío y caché deshabilitada
     */
    @PostMapping
    public ResponseEntity<Void> solicitar(@Valid @RequestBody SolicitarRecuperacionDto datos) {
        String correo = datos.correo().toLowerCase(Locale.ROOT);
        try {
            ejecutor.execute(() -> {
                try {
                    servicio.solicitar(correo);
                } catch (RuntimeException excepcion) {
                    LOG.warn("No se pudo procesar una solicitud de recuperación.");
                }
            });
        } catch (TaskRejectedException excepcion) {
            LOG.warn("Se descartó una solicitud de recuperación porque la cola está llena.");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).cacheControl(CacheControl.noStore()).build();
    }

    /**
     * Comprueba la vigencia del enlace sin consumirlo.
     * @param datos token codificado validado
     * @return estado 204 sin cuerpo y con caché deshabilitada
     */
    @PostMapping("/validar")
    public ResponseEntity<Void> validar(@Valid @RequestBody ValidarRecuperacionDto datos) {
        servicio.validar(datos.token());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    /**
     * Cambia la contraseña y consume el enlace en una transacción.
     * @param datos token de un solo uso y contraseña nueva
     * @return estado 204 sin cuerpo y con caché deshabilitada
     */
    @PostMapping("/confirmar")
    public ResponseEntity<Void> confirmar(@Valid @RequestBody ConfirmarRecuperacionDto datos) {
        servicio.confirmar(datos);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
