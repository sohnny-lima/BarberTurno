package pe.barberturno.billing.dto;

import java.time.OffsetDateTime;

/**
 * Confirmación de negocio nuevo con el vencimiento de prueba, si aplica.
 * @param slug ruta pública canónica creada
 * @param nombre nombre visible del negocio
 * @param pruebaFin fin de prueba, siempre presente: sin prueba disponible el alta se rechaza con 409 PRUEBA_YA_USADA
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record NegocioRegistradoDto(String slug, String nombre, OffsetDateTime pruebaFin) { }
