package pe.barberturno.billing;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.barberturno.billing.dto.PlanesDto;

/**
 * Publica la fuente única de planes y precios comerciales.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
public class PlanesController {
    private final SuscripcionService suscripciones;

    /**
     * Recibe el catálogo comercial calculado por el servidor.
     * @param suscripciones servicio del catálogo y configuración pública
     */
    public PlanesController(SuscripcionService suscripciones) { this.suscripciones = suscripciones; }

    /**
     * Publica disponibilidad de registro, días de prueba y catálogo de planes.
     * @return catálogo vigente sin información de negocios ni cuentas
     */
    @GetMapping("/api/planes")
    public PlanesDto listar() {
        return new PlanesDto(suscripciones.registroAbierto(), suscripciones.diasPrueba(),
                suscripciones.catalogo());
    }
}
