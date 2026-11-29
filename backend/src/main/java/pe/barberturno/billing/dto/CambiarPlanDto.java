package pe.barberturno.billing.dto;

import jakarta.validation.constraints.NotNull;
import pe.barberturno.billing.Plan;

/**
 * Cambio administrativo de plan sin realizar un pago.
 * @param plan nuevo plan del negocio
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record CambiarPlanDto(@NotNull Plan plan) { }
