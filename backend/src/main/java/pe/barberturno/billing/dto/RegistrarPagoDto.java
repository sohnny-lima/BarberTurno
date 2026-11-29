package pe.barberturno.billing.dto;

import jakarta.validation.constraints.*;
import pe.barberturno.billing.Plan;

/**
 * Datos del pago manual; el importe lo calcula el servidor desde el catálogo.
 * @param plan plan adquirido
 * @param meses cantidad de meses pagados, de uno a doce
 * @param medio medio de pago permitido
 * @param referencia referencia opcional sin datos sensibles
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record RegistrarPagoDto(@NotNull Plan plan, @Min(1) @Max(12) int meses,
        @NotBlank @Pattern(regexp = "YAPE|PLIN|TRANSFERENCIA|EFECTIVO|OTRO") String medio,
        @Size(max = 80) String referencia) { }
