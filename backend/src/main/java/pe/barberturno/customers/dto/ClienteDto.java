package pe.barberturno.customers.dto;

import pe.barberturno.customers.Cliente;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/**
 * Datos locales visibles para quienes gestionan el negocio, sin credenciales ni identidad global.
 * @param id identificador de la ficha, no de la cuenta (V2-DA-29)
 * @param nombre nombre local
 * @param telefono contacto local opcional
 * @param activo vigencia del papel de cliente
 * @param notaEquipo preferencias locales; omitidas en el alta propia
 * @param notaActualizadaEn última edición o retirada; omitida sin permiso
 * @param puedeAnotar permiso del equipo; omitido en el alta propia
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record ClienteDto(long id, String nombre, String telefono, boolean activo,
        @JsonInclude(JsonInclude.Include.NON_NULL) String notaEquipo,
        @JsonInclude(JsonInclude.Include.NON_NULL) Instant notaActualizadaEn,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean puedeAnotar) {
    /**
     * Proyecta exclusivamente las columnas locales autorizadas.
     * @param cliente ficha visible en el negocio actual
     * @return datos de la ficha sin información de su cuenta
     */
    public static ClienteDto desde(Cliente cliente) {
        return desde(cliente, false);
    }

    /**
     * Expone preferencias de fichas identificables únicamente con el permiso del equipo.
     * @param cliente ficha visible bajo RLS
     * @param equipo autorización explícita para leer y editar la nota
     * @return datos locales con nota solo para el equipo autorizado
     */
    public static ClienteDto desde(Cliente cliente, boolean equipo) {
        equipo = equipo && !cliente.isAnonimizada();
        return new ClienteDto(cliente.getId(), cliente.getNombre(), cliente.getTelefono(), cliente.isActivo(),
                equipo ? cliente.getNotaEquipo() : null, equipo ? cliente.getNotaActualizadaEn() : null,
                equipo ? Boolean.TRUE : null);
    }
}
