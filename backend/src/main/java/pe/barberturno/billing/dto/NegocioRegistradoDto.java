package pe.barberturno.billing.dto;

import java.time.OffsetDateTime;

/**
 * Confirmación de negocio nuevo con el vencimiento de prueba, si aplica.
 * @param slug ruta pública canónica creada
 * @param nombre nombre visible del negocio
 * @param pruebaFin fin de prueba, vacío en una alta autenticada sin prueba disponible
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record NegocioRegistradoDto(String slug, String nombre, OffsetDateTime pruebaFin) { }
