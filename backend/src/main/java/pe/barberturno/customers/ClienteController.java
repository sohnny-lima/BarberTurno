package pe.barberturno.customers;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.web.PaginaDto;
import pe.barberturno.customers.dto.*;

/**
 * Consulta y edición de fichas para PROPIETARIO/ENCARGADO y alta propia para cualquier cuenta.
 * Todas las escrituras exigen sesión y CSRF.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
@RequestMapping("/api/clientes")
public class ClienteController {
    private final ClienteService clientes;
    private final ClienteAltaService altas;

    /**
     * Delega persistencia y autorización del ámbito al servicio Java.
     * @param clientes operaciones transaccionales sobre fichas
     * @param altas creación de la ficha propia, disponible para toda cuenta autenticada
     */
    public ClienteController(ClienteService clientes, ClienteAltaService altas) { this.clientes = clientes; this.altas = altas; }

    /**
     * Lista paginadamente las fichas identificables del negocio actual con métricas agregadas de reservas.
     * @param q búsqueda opcional de 2 a 60 caracteres en nombre o teléfono
     * @param activos {@code true} por defecto para solo activas; {@code false} incluye inactivas no anonimizadas
     * @param pagina índice desde cero, predeterminado cero
     * @param tamano tamaño de uno a cien, predeterminado veinte
     * @param actor identidad revalidada en el negocio actual
     * @return página de fichas ordenadas por nombre e identificador
     * @throws NegocioException PROHIBIDO si falta permiso de gestión; VALIDACION si los parámetros son inválidos
     */
    @GetMapping
    public PaginaDto<ClienteResumenDto> listar(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "true") boolean activos,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return clientes.listar(q, activos, pagina, tamano, actor);
    }

    /**
     * Da de alta exclusivamente a la cuenta autenticada, con CSRF y sin aceptar ids del cuerpo.
     * @param actor identidad revalidada, con cualquier rol local o sin relación previa
     * @return ficha propia y estado 201
     * @throws NegocioException CONFLICTO si la cuenta ya tiene una ficha en este negocio
     */
    @PostMapping("/alta")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public ClienteDto alta(@AuthenticationPrincipal UsuarioAutenticado actor) { return altas.alta(actor.id()); }

    /**
     * GET de una ficha por su id local, con 404 uniforme para ids ajenos o inexistentes.
     * @param id identificador de la ficha
     * @param actor identidad revalidada en el negocio actual
     * @return datos locales sin información de la cuenta
     * @throws NegocioException si falta permiso de gestión o la ficha no es visible
     */
    @GetMapping("/{id}")
    public ClienteDto obtener(@PathVariable long id, @AuthenticationPrincipal UsuarioAutenticado actor) {
        return clientes.obtener(id, actor);
    }

    /**
     * PATCH de nombre y teléfono locales; nunca modifica la identidad global.
     * @param id identificador de la ficha
     * @param datos campos locales validados por MVC
     * @param actor identidad revalidada en el negocio actual
     * @return datos locales actualizados
     * @throws NegocioException si falta permiso de gestión o la ficha no es visible
     */
    @PatchMapping("/{id}")
    public ClienteDto editar(@PathVariable long id, @Valid @RequestBody EditarClienteDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return clientes.editar(id, datos, actor);
    }
}
