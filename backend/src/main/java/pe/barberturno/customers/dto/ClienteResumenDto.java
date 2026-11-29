package pe.barberturno.customers.dto;

import java.time.OffsetDateTime;
import pe.barberturno.common.time.TiempoNegocio;
import pe.barberturno.customers.Cliente;
import pe.barberturno.customers.ClienteMetricas;

/**
 * Resumen de una ficha local en el listado de gestión con métricas agregadas de reservas (V2-DA-136).
 * Expone si la ficha tiene cuenta vinculada mediante un booleano, sin revelar su correo ni identidad global.
 * @param id identificador local de la ficha en el negocio actual
 * @param nombre nombre local del cliente
 * @param telefono teléfono local opcional
 * @param activo vigencia del papel de cliente en el negocio
 * @param tieneCuenta {@code true} si la ficha está vinculada a una cuenta web
 * @param citas total de reservas registradas para la ficha en el negocio
 * @param completadas total de reservas en estado {@code COMPLETADA}
 * @param inasistencias total de reservas en estado {@code NO_ASISTIO}
 * @param canceladas total de reservas en estado {@code CANCELADA}
 * @param ultimaVisita inicio en Lima de la última reserva {@code COMPLETADA}, o {@code null}
 * @param proximaCita inicio en Lima de la próxima reserva {@code PENDIENTE} o {@code CONFIRMADA} futura, o {@code null}
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record ClienteResumenDto(long id, String nombre, String telefono, boolean activo, boolean tieneCuenta,
        long citas, long completadas, long inasistencias, long canceladas,
        OffsetDateTime ultimaVisita, OffsetDateTime proximaCita) {

    /**
     * Construye el resumen combinando los datos locales de la ficha con sus métricas agregadas.
     * @param cliente ficha local visible del negocio actual
     * @param metricas métricas agregadas de reservas de la ficha, o {@code null} si no registra reservas
     * @return proyección para la tabla o tarjeta de clientes, con instantes convertidos a Lima
     */
    public static ClienteResumenDto desde(Cliente cliente, ClienteMetricas metricas) {
        boolean tieneCuenta = cliente.getUsuario() != null;
        if (metricas == null) {
            return new ClienteResumenDto(cliente.getId(), cliente.getNombre(), cliente.getTelefono(),
                    cliente.isActivo(), tieneCuenta, 0L, 0L, 0L, 0L, null, null);
        }
        return new ClienteResumenDto(cliente.getId(), cliente.getNombre(), cliente.getTelefono(),
                cliente.isActivo(), tieneCuenta, metricas.citas(), metricas.completadas(),
                metricas.inasistencias(), metricas.canceladas(),
                metricas.ultimaVisita() == null ? null : TiempoNegocio.aLima(metricas.ultimaVisita()),
                metricas.proximaCita() == null ? null : TiempoNegocio.aLima(metricas.proximaCita()));
    }
}
