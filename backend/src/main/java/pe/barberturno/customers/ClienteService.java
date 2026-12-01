package pe.barberturno.customers;

import java.time.Clock;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.common.error.*;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.web.PaginaDto;
import pe.barberturno.customers.dto.*;
import pe.barberturno.platform.RolNegocio;

/**
 * Consulta y edición de fichas por PROPIETARIO/ENCARGADO, sin cambios en la cuenta (V2-RN-16).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class ClienteService {
    private final pe.barberturno.common.tenancy.ProveedorNegocioActual negocio;
    private final ClienteRepository clientes;
    private final Clock reloj;

    /**
     * Recibe persistencia con RLS y el reloj para fechar la edición local.
     * @param negocio ámbito de la petición, adicional a la barrera RLS
     * @param clientes fichas del negocio de cada transacción
     * @param reloj fuente de instantes del servicio
     */
    public ClienteService(ClienteRepository clientes, Clock reloj, pe.barberturno.common.tenancy.ProveedorNegocioActual negocio) {
        this.negocio = negocio;
        this.clientes = clientes;
        this.reloj = reloj;
    }

    /**
     * Lista paginadamente las fichas no anonimizadas del negocio actual con recuentos agregados en una sola consulta.
     * @param q fragmento opcional de 2 a 60 caracteres para buscar en nombre o teléfono; en blanco equivale a todos
     * @param activos {@code true} para solo fichas activas; {@code false} para todas las no anonimizadas
     * @param pagina índice desde cero
     * @param tamano tamaño de página entre 1 y 100
     * @param actor personal con pertenencia activa de gestión ({@code PROPIETARIO} o {@code ENCARGADO})
     * @return página ordenada por nombre e identificador con métricas de reservas
     * @throws NegocioException PROHIBIDO si el actor no gestiona; VALIDACION si {@code q} o la paginación son inválidos
     */
    @Transactional(readOnly = true)
    public PaginaDto<ClienteResumenDto> listar(String q, boolean activos, int pagina, int tamano,
            UsuarioAutenticado actor) {
        exigirGestion(actor);
        if (pagina < 0 || tamano < 1 || tamano > 100) {
            throw new NegocioException(ErrorCodigo.VALIDACION, "Página o tamaño inválidos.");
        }
        String texto = q == null ? "" : q.trim();
        if (!texto.isEmpty() && (texto.length() < 2 || texto.length() > 60)) {
            throw new NegocioException(ErrorCodigo.VALIDACION, "La búsqueda debe tener entre 2 y 60 caracteres.");
        }
        boolean filtrar = !texto.isEmpty();
        String patron = filtrar
                ? "%" + texto.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%"
                : "%";
        long negocioId = negocio.negocioActual().orElseThrow();
        var paginaFichas = clientes.listarPorNegocio(negocioId, activos, filtrar, patron,
                PageRequest.of(pagina, tamano, Sort.by("nombre", "id")));
        if (paginaFichas.isEmpty()) {
            return PaginaDto.desde(paginaFichas.map(c -> ClienteResumenDto.desde(c, null)));
        }
        var ids = paginaFichas.getContent().stream().map(Cliente::getId).toList();
        var metricas = clientes.resumirReservasPorClientes(negocioId, ids, reloj.instant()).stream()
                .collect(Collectors.toMap(ClienteMetricas::clienteId, Function.identity()));
        return PaginaDto.desde(paginaFichas.map(c -> ClienteResumenDto.desde(c, metricas.get(c.getId()))));
    }

    /**
     * Consulta por id de ficha; las fichas ajenas se ocultan como inexistentes.
     * @param id identificador de ficha solicitado
     * @param actor personal con pertenencia activa de gestión
     * @return datos locales de la ficha visible
     * @throws NegocioException PROHIBIDO si el actor no gestiona; NO_ENCONTRADO si la ficha no es visible
     */
    @Transactional(readOnly = true)
    public ClienteDto obtener(long id, UsuarioAutenticado actor) {
        exigirGestion(actor);
        return ClienteDto.desde(clientes.findByNegocioIdAndId(negocio.negocioActual().orElseThrow(), id).orElseThrow(this::noEncontrado), true);
    }

    /**
     * Serializa la edición en la propia ficha; no carga ni modifica su cuenta o fichas de otros negocios.
     * @param id identificador de ficha solicitado
     * @param datos nombre y teléfono locales validados por MVC
     * @param actor personal con pertenencia activa de gestión
     * @return datos locales guardados
     * @throws NegocioException PROHIBIDO si el actor no gestiona; NO_ENCONTRADO si la ficha no es visible
     */
    @Transactional
    public ClienteDto editar(long id, EditarClienteDto datos, UsuarioAutenticado actor) {
        exigirGestion(actor);
        var cliente = clientes.bloquearEnNegocio(negocio.negocioActual().orElseThrow(), id).orElseThrow(this::noEncontrado);
        cliente.actualizarDatos(datos.nombre(), datos.telefono(), reloj.instant());
        return ClienteDto.desde(clientes.saveAndFlush(cliente), true);
    }

    private void exigirGestion(UsuarioAutenticado actor) {
        if (actor == null || actor.rolNegocio().filter(r -> r == RolNegocio.PROPIETARIO || r == RolNegocio.ENCARGADO).isEmpty()) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO, "Se requiere permiso de gestión del negocio.");
        }
    }

    private NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No se encontró la ficha del cliente.");
    }
}
