package pe.barberturno.billing;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.barberturno.billing.dto.*;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.ProveedorNegocioActual;

/**
 * API de lectura/cancelación del negocio y administración global de suscripciones.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
public class SuscripcionController {
    private final SuscripcionService suscripciones;
    private final ProveedorNegocioActual negocio;

    /**
     * Recibe servicio comercial y ámbito resuelto desde la ruta canónica.
     * @param suscripciones operaciones autorizadas de suscripción
     * @param negocio contexto fijado por el resolutor antes de autenticación
     */
    public SuscripcionController(SuscripcionService suscripciones, ProveedorNegocioActual negocio) {
        this.suscripciones = suscripciones;
        this.negocio = negocio;
    }

    /**
     * Lee el plan del negocio actual; Seguridad exige rol ADMIN local.
     * @return estado efectivo y propiedades del plan
     */
    @GetMapping("/api/suscripcion")
    public SuscripcionDto consultar() {
        return suscripciones.consultar(negocio.negocioActual().orElseThrow());
    }

    /**
     * Marca no renovación; el servicio exige que la identidad sea PROPIETARIO.
     * @param actor principal revalidado del negocio actual
     * @return respuesta vacía 204
     */
    @PostMapping("/api/suscripcion/cancelacion")
    public ResponseEntity<Void> cancelar(@AuthenticationPrincipal UsuarioAutenticado actor) {
        suscripciones.cancelar(negocio.negocioActual().orElseThrow(), actor);
        return ResponseEntity.noContent().build();
    }

    /**
     * Consulta una suscripción y pagos históricos como administrador global.
     * @param id negocio de la ruta de plataforma
     * @param actor identidad global revalidada
     * @return estado y pagos en orden cronológico inverso
     */
    @GetMapping("/api/plataforma/negocios/{id}/suscripcion")
    public SuscripcionPlataformaDto consultarPlataforma(@PathVariable long id,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return suscripciones.consultarPlataforma(id, actor);
    }

    /**
     * Inicia la prueba de un piloto con auditoría transaccional.
     * @param id negocio piloto
     * @param actor administrador global revalidado
     * @return suscripción iniciada
     */
    @PostMapping("/api/plataforma/negocios/{id}/suscripcion/prueba")
    public SuscripcionDto iniciarPrueba(@PathVariable long id,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return suscripciones.iniciarPrueba(id, actor);
    }

    /**
     * Cambia el plan guardado sin registrar pago.
     * @param id negocio de plataforma
     * @param datos nuevo plan validado
     * @param actor administrador global revalidado
     * @return suscripción actualizada
     */
    @PatchMapping("/api/plataforma/negocios/{id}/suscripcion")
    public SuscripcionDto cambiarPlan(@PathVariable long id, @Valid @RequestBody CambiarPlanDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return suscripciones.cambiarPlan(id, datos.plan(), actor);
    }

    /**
     * Registra el pago manual calculado desde el plan y meses recibidos.
     * @param id negocio cubierto
     * @param datos pago validado, sin importe controlado por el cliente
     * @param actor administrador global que concilió el pago
     * @return suscripción reactivada con estado actualizado
     */
    @PostMapping("/api/plataforma/negocios/{id}/suscripcion/pagos")
    public ResponseEntity<SuscripcionDto> registrarPago(@PathVariable long id,
            @Valid @RequestBody RegistrarPagoDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return ResponseEntity.status(201).body(suscripciones.registrarPago(id, datos, actor));
    }
}
