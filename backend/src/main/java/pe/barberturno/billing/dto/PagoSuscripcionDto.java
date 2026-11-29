package pe.barberturno.billing.dto;

import java.time.OffsetDateTime;
import pe.barberturno.billing.Plan;

/**
 * Instantánea inmutable de un pago manual registrado por la plataforma.
 * @param id identificador del pago
 * @param plan plan facturado
 * @param meses duración adquirida
 * @param montoCentimos importe calculado al registrar
 * @param moneda moneda del importe
 * @param periodoInicio primer instante cubierto
 * @param periodoFin primer instante no cubierto
 * @param medio medio informado por plataforma
 * @param referencia referencia opcional del comprobante
 * @param registradoEn instante de registro
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record PagoSuscripcionDto(long id, Plan plan, int meses, int montoCentimos, String moneda,
        OffsetDateTime periodoInicio, OffsetDateTime periodoFin, String medio, String referencia,
        OffsetDateTime registradoEn) { }
