package pe.barberturno.customers;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.common.error.*;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.tenancy.ProveedorNegocioActual;
import pe.barberturno.customers.dto.*;
import pe.barberturno.reservations.ReservaRepository;
import pe.barberturno.users.UsuarioRepository;

/**
 * Edita notas bajo el bloqueo de la ficha y sin registrar su contenido en auditorías o logs.
 * No modifica disponibilidad, estado ni versión de las reservas.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class NotaClienteService {
    private final ClienteRepository clientes;
    private final ReservaRepository reservas;
    private final UsuarioRepository usuarios;
    private final ProveedorNegocioActual negocio;
    private final EntityManager entidades;
    private final Clock reloj;

    /**
     * Recibe persistencia aislada por negocio y el reloj del servidor.
     * @param clientes fichas y bloqueo de edición local
     * @param reservas citas para comprobar la asignación del profesional
     * @param usuarios referencia de la cuenta que edita
     * @param negocio ámbito revalidado de la petición
     * @param entidades consulta transaccional del estado del negocio
     * @param reloj fuente de instantes de edición
     */
    public NotaClienteService(ClienteRepository clientes, ReservaRepository reservas, UsuarioRepository usuarios,
            ProveedorNegocioActual negocio, EntityManager entidades, Clock reloj) {
        this.clientes = clientes; this.reservas = reservas; this.usuarios = usuarios;
        this.negocio = negocio; this.entidades = entidades; this.reloj = reloj;
    }

    /**
     * Sustituye la nota de una ficha visible para gestión.
     * @param id identidad local de la ficha, nunca de la cuenta
     * @param datos texto validado, blanco para retirar
     * @param actor propietario o encargado del ámbito
     * @return ficha con preferencias locales autorizadas
     * @throws NegocioException si falta gestión, la ficha no es visible o el negocio está suspendido
     */
    @Transactional
    public ClienteDto anotarFicha(long id, AnotarClienteDto datos, UsuarioAutenticado actor) {
        if (!PermisosNotaCliente.gestiona(actor)) throw new NegocioException(ErrorCodigo.PROHIBIDO,
                "Se requiere permiso de gestión del negocio.");
        return guardar(id, datos, actor, null);
    }

    /**
     * Usa una cita como autorización para el profesional asignado, además de gestión.
     * @param id identidad de la reserva protegida por RLS
     * @param datos texto validado de las preferencias
     * @param actor integrante del equipo que intenta editar
     * @return ficha local actualizada; no expone la identidad global
     * @throws NegocioException si la cita es ajena o inexistente, o el negocio está suspendido
     */
    @Transactional
    public ClienteDto anotarDesdeReserva(long id, AnotarClienteDto datos, UsuarioAutenticado actor) {
        var reserva = reservas.leerParaReprogramar(id).orElseThrow(this::noEncontrado);
        exigirAsignacion(actor, reserva);
        return guardar(reserva.clienteId(), datos, actor, id);
    }

    private ClienteDto guardar(long id, AnotarClienteDto datos, UsuarioAutenticado actor, Long reservaId) {
        long ambito = negocio.negocioActual().orElseThrow();
        var ficha = clientes.bloquearEnNegocio(ambito, id).orElseThrow(this::noEncontrado);
        // Reprogramar también bloquea primero la ficha: revalidar la asignación después de esperar.
        if (reservaId != null) exigirAsignacion(actor, reservas.leerParaReprogramar(reservaId).orElseThrow(this::noEncontrado));
        if ("SUSPENDIDO".equals(entidades.createNativeQuery("select estado from negocio where id=:id", String.class)
                .setParameter("id", ambito).getSingleResult())) {
            throw new NegocioException(ErrorCodigo.NEGOCIO_SUSPENDIDO, "El negocio está suspendido y solo admite consultas.");
        }
        ficha.anotar(datos.texto(), usuarios.getReferenceById(actor.id()), reloj.instant());
        return ClienteDto.desde(clientes.saveAndFlush(ficha), true);
    }

    private void exigirAsignacion(UsuarioAutenticado actor, pe.barberturno.reservations.ReservaLectura reserva) {
        if (!PermisosNotaCliente.gestiona(actor) && (actor == null || actor.rol() != pe.barberturno.users.Rol.BARBERO
                || actor.rolNegocio().filter(r -> r == pe.barberturno.platform.RolNegocio.BARBERO).isEmpty()
                || actor.barberoId().filter(id -> id == reserva.barberoId()).isEmpty()
                || actor.id() != reserva.asignadoId())) throw noEncontrado();
    }

    private NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No se encontró la ficha o la cita.");
    }
}
