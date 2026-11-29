package pe.barberturno.billing.dto;

import java.time.OffsetDateTime;
import java.util.List;
import pe.barberturno.billing.EstadoSuscripcion;
import pe.barberturno.billing.Funcion;
import pe.barberturno.billing.Modalidad;
import pe.barberturno.billing.Plan;

/**
 * Proyección del estado comercial efectivo sin revelar identificadores internos.
 * @param plan plan actual
 * @param modalidad origen del acceso
 * @param estado estado derivado con el reloj del servidor
 * @param operativa si se admiten escrituras según la suscripción
 * @param pruebaFin fin de prueba, cuando corresponde
 * @param periodoFin fin del periodo pagado, cuando corresponde
 * @param graciaFin fin del periodo de gracia pagado, cuando corresponde
 * @param cancelada marca de no renovación
 * @param diasRestantes días completos redondeados hacia arriba hasta el límite vigente
 * @param limiteBarberos máximo del plan
 * @param funciones funciones incluidas
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record SuscripcionDto(Plan plan, Modalidad modalidad, EstadoSuscripcion estado,
        boolean operativa, OffsetDateTime pruebaFin, OffsetDateTime periodoFin,
        OffsetDateTime graciaFin, boolean cancelada, Integer diasRestantes,
        int limiteBarberos, List<Funcion> funciones) { }
