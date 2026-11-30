package pe.barberturno.billing.dto;

import java.util.List;
import pe.barberturno.billing.Plan;

/**
 * Plan publicado para el registro y la comparación comercial.
 * @param codigo identificador estable del catálogo
 * @param nombre nombre visible del plan
 * @param precioCentimos precio mensual en céntimos de PEN
 * @param moneda código de moneda ISO 4217
 * @param limiteBarberos máximo de barberos activos
 * @param funciones códigos de funciones incluidas
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record PlanDto(Plan codigo, String nombre, int precioCentimos, String moneda,
        int limiteBarberos, List<String> funciones) { }
