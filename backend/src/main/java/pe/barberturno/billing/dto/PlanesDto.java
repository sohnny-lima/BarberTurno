package pe.barberturno.billing.dto;

import java.util.List;

/**
 * Catálogo público y estado del registro de negocios.
 * @param registroAbierto indica si se permiten altas de negocios
 * @param diasPrueba duración de la prueba en días de 24 horas
 * @param planes catálogo disponible
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record PlanesDto(boolean registroAbierto, int diasPrueba, List<PlanDto> planes) { }
