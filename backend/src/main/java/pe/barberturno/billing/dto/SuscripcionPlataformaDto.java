package pe.barberturno.billing.dto;

import java.time.OffsetDateTime;
import java.util.List;
import pe.barberturno.billing.EstadoSuscripcion;
import pe.barberturno.billing.Funcion;
import pe.barberturno.billing.Modalidad;
import pe.barberturno.billing.Plan;

/**
 * Suscripción y pagos históricos visibles exclusivamente para administración de plataforma.
 * @param plan plan actual
 * @param modalidad origen del acceso
 * @param estado estado derivado con el reloj del servidor
 * @param operativa si se admiten escrituras según la suscripción
 * @param pruebaFin fin de prueba, cuando corresponde
 * @param periodoFin fin del periodo pagado, cuando corresponde
 * @param graciaFin fin del periodo de gracia pagado, cuando corresponde
 * @param cancelada marca de no renovación
 * @param diasRestantes días redondeados hacia arriba hasta el límite operativo
 * @param limiteBarberos límite aplicable por el plan
 * @param funciones funciones incluidas en el catálogo
 * @param pagos pagos manuales en orden cronológico inverso
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record SuscripcionPlataformaDto(Plan plan, Modalidad modalidad, EstadoSuscripcion estado,
        boolean operativa, OffsetDateTime pruebaFin, OffsetDateTime periodoFin,
        OffsetDateTime graciaFin, boolean cancelada, Integer diasRestantes, int limiteBarberos,
        List<Funcion> funciones, List<PagoSuscripcionDto> pagos) { }
