package pe.barberturno.reservations.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import pe.barberturno.common.config.ParametrosReserva;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.reservations.*;
import pe.barberturno.users.Rol;
import pe.barberturno.customers.PermisosNotaCliente;

/**
 * Proyección §6.3 con referencias RN-13 y permisos calculados únicamente por el servidor (DA-15).
 * @param id identidad persistida
 * @param codigo código público BT seguido de la identidad
 * @param cliente propietario con teléfono visible solo para personal
 * @param barbero perfil de atención
 * @param servicio servicio contratado
 * @param inicio inicio inclusivo con desfase de Lima
 * @param fin fin exclusivo con desfase de Lima
 * @param duracionMin minutos copiados al crear
 * @param precioRef precio referencial copiado, en soles
 * @param estado estado vigente RN-10
 * @param version versión optimista vigente
 * @param permisos acciones disponibles para el actor
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record ReservaDto(long id, String codigo, ClienteDto cliente, RecursoDto barbero,
        RecursoDto servicio, OffsetDateTime inicio, OffsetDateTime fin, short duracionMin,
        BigDecimal precioRef, EstadoReserva estado, int version, PermisosDto permisos) {
    /**
     * Datos mínimos del propietario; omite el teléfono cuando el actor es CLIENTE.
     * @param id cuenta propietaria, anulable; nunca id de ficha (V2-DA-69)
     * @param fichaId identidad local siempre presente
     * @param nombre nombre visible
     * @param telefono contacto para personal o nulo
     * @param notaEquipo preferencias locales solo para el equipo autorizado
     * @param notaActualizadaEn última edición o retirada de la nota, omitida sin permiso
     * @param puedeAnotar permiso del servidor, omitido para clientes y personal no asignado
     * @author Sohnny Walter Lima Infanzón
     * @version 1.0
     */
    public record ClienteDto(Long id, long fichaId, String nombre,
            @JsonInclude(JsonInclude.Include.NON_NULL) String telefono,
            @JsonInclude(JsonInclude.Include.NON_NULL) String notaEquipo,
            @JsonInclude(JsonInclude.Include.NON_NULL) Instant notaActualizadaEn,
            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean puedeAnotar) { }

    /**
     * Identidad y nombre de un recurso contratado, sin datos internos del catálogo o personal.
     * @param id identidad persistida
     * @param nombre nombre visible
     * @author Sohnny Walter Lima Infanzón
     * @version 1.0
     */
    public record RecursoDto(long id, String nombre) { }

    /**
     * Capacidades por propiedad, estado y ventana RN-07/08/11/12.
     * @param reprogramar permite cambiar una CONFIRMADA
     * @param cancelar permite cancelar PENDIENTE o CONFIRMADA
     * @param transiciones destinos operativos permitidos, excluye CANCELADA
     * @author Sohnny Walter Lima Infanzón
     * @version 1.0
     */
    public record PermisosDto(boolean reprogramar, boolean cancelar,
            List<EstadoReserva> transiciones) { }

    /**
     * Mapea dentro de la transacción y combina identidad con las políticas puras.
     * El permiso administrativo indica capacidad; la acción posterior exigirá un motivo real.
     * Las fichas anonimizadas omiten la nota y la capacidad de editarla.
     * @param reserva entidad con relaciones accesibles
     * @param actor identidad revalidada que recibe el DTO
     * @param ahora instante de evaluación del Clock
     * @param parametros ventanas configuradas de negocio
     * @return proyección sin teléfono para clientes ni permisos sobre reservas ajenas
     */
    public static ReservaDto desde(Reserva reserva, UsuarioAutenticado actor, Instant ahora,
            ParametrosReserva parametros) {
        boolean propietario = actor.rol() == Rol.CLIENTE && reserva.getCliente().getUsuario() != null && actor.id() == reserva.getCliente().getUsuario().getId();
        boolean asignado = actor.barberoId().filter(reserva.getBarbero().getId()::equals).isPresent();
        boolean equipo = !reserva.getCliente().isAnonimizada() && PermisosNotaCliente.sobreReserva(actor, reserva);
        var permisos = PermisosReserva.calcular(reserva, actor.rol(), propietario, asignado, ahora, parametros);
        return new ReservaDto(reserva.getId(), "BT-" + reserva.getId(),
                new ClienteDto(reserva.getCliente().getUsuario() == null ? null : reserva.getCliente().getUsuario().getId(),
                        reserva.getCliente().getId(), reserva.getCliente().getNombre(),
                        actor.rol() == Rol.CLIENTE ? null : reserva.getCliente().getTelefono(),
                        equipo ? reserva.getCliente().getNotaEquipo() : null,
                        equipo ? reserva.getCliente().getNotaActualizadaEn() : null, equipo ? Boolean.TRUE : null),
                new RecursoDto(reserva.getBarbero().getId(), reserva.getBarbero().getNombreVisible()),
                new RecursoDto(reserva.getServicio().getId(), reserva.getServicio().getNombre()),
                TiempoNegocio.aLima(reserva.getInicio()), TiempoNegocio.aLima(reserva.getFin()),
                reserva.getDuracionRefMin(), reserva.getPrecioRef().setScale(2), reserva.getEstado(),
                reserva.getVersion(), permisos);
    }
}
