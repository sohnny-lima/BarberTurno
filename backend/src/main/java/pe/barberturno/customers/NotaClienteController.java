package pe.barberturno.customers;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.customers.dto.*;

/**
 * Escrituras de preferencias del equipo con sesión, CSRF y autorización transaccional.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
public class NotaClienteController {
    private final NotaClienteService notas;

    /**
     * Recibe las operaciones de notas aisladas por negocio.
     * @param notas servicio responsable de permisos y persistencia
     */
    public NotaClienteController(NotaClienteService notas) { this.notas = notas; }

    /**
     * Guarda las preferencias desde la ficha de gestión.
     * @param id identidad de la ficha del negocio actual
     * @param datos texto de hasta quinientos caracteres
     * @param actor propietario o encargado revalidado
     * @return ficha con la nota guardada
     * @throws NegocioException si falta permiso, la ficha es ajena o el negocio está suspendido
     */
    @PutMapping("/api/clientes/{id}/nota")
    public ClienteDto anotarFicha(@PathVariable long id, @Valid @RequestBody AnotarClienteDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return notas.anotarFicha(id, datos, actor);
    }

    /**
     * Guarda las preferencias desde una cita asignada o gestionada por el actor.
     * @param id identidad de la cita del negocio actual
     * @param datos texto validado de las preferencias
     * @param actor integrante del equipo revalidado
     * @return ficha local con la nota guardada
     * @throws NegocioException si la cita es ajena o inexistente, o el negocio está suspendido
     */
    @PutMapping("/api/reservas/{id}/nota-cliente")
    public ClienteDto anotarDesdeReserva(@PathVariable long id, @Valid @RequestBody AnotarClienteDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return notas.anotarDesdeReserva(id, datos, actor);
    }
}
