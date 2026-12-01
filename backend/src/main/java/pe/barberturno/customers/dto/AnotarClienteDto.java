package pe.barberturno.customers.dto;

import jakarta.validation.constraints.Size;

/**
 * Preferencias de atención locales sin historial ni datos destinados al cliente.
 * @param texto nota de hasta quinientos caracteres; nulo o blanco la retira
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record AnotarClienteDto(@Size(max = 500) String texto) { }
