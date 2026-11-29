package pe.barberturno.auth.recuperacion;

import jakarta.validation.Valid;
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
    private final RecuperacionAccesoService servicio;

    /**
     * Inyecta el servicio global de recuperación sin inferir un negocio desde la ruta.
     * @param servicio gestor transaccional de capacidades de un solo uso
     */
    public RecuperacionAccesoController(RecuperacionAccesoService servicio) {
        this.servicio = servicio;
    }

    /**
     * Acepta siempre la solicitud con 202 y cuerpo vacío para no revelar cuentas registradas.
     * @param datos correo validado
     * @return estado 202 con cuerpo vacío y caché deshabilitada
     */
    @PostMapping
    public ResponseEntity<Void> solicitar(@Valid @RequestBody SolicitarRecuperacionDto datos) {
        servicio.solicitar(datos.correo());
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
