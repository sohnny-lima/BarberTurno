package pe.barberturno.customers;

import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.platform.RolNegocio;
import pe.barberturno.reservations.Reserva;
import pe.barberturno.users.Rol;

/**
 * Política pura de mínimo privilegio para notas sobre recursos ya aislados por RLS.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public final class PermisosNotaCliente {
    private PermisosNotaCliente() { }

    /**
     * Comprueba la pertenencia de gestión revalidada en el negocio de la petición.
     * @param actor identidad vigente o nula sin sesión
     * @return si es propietario o encargado del ámbito actual
     */
    public static boolean gestiona(UsuarioAutenticado actor) {
        return actor != null && actor.rol() == Rol.ADMIN && actor.rolNegocio()
                .filter(r -> r == RolNegocio.PROPIETARIO || r == RolNegocio.ENCARGADO).isPresent();
    }

    /**
     * Permite gestión o barbero asignado, nunca el papel cliente aunque tenga un perfil profesional.
     * @param actor identidad revalidada del negocio actual
     * @param reserva cita obtenida en el mismo ámbito y protegida por RLS
     * @return permiso de lectura y edición de la nota local
     */
    public static boolean sobreReserva(UsuarioAutenticado actor, Reserva reserva) {
        return gestiona(actor) || actor != null && actor.rol() == Rol.BARBERO
                && actor.rolNegocio().filter(r -> r == RolNegocio.BARBERO).isPresent()
                && actor.barberoId().filter(reserva.getBarbero().getId()::equals).isPresent()
                && actor.id() == reserva.getBarbero().getUsuario().getId();
    }
}
