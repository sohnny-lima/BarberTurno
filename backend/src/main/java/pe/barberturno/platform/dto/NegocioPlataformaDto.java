package pe.barberturno.platform.dto;

import java.time.OffsetDateTime;
import pe.barberturno.billing.EstadoSuscripcion;
import pe.barberturno.billing.Plan;
import pe.barberturno.platform.EstadoNegocio;

/**
 * Proyección global sin datos operativos ni personales del negocio.
 * @param id identificador de plataforma
 * @param slug ruta pública canónica
 * @param nombre denominación pública
 * @param estado disponibilidad administrativa
 * @param miembrosActivos número de membresías activas con cuenta habilitada
 * @param plan plan comercial guardado
 * @param estadoSuscripcion estado efectivo calculado con el Clock
 * @param vence fin de prueba o del periodo pagado; nulo para PILOTO
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record NegocioPlataformaDto(long id, String slug, String nombre, EstadoNegocio estado,
        long miembrosActivos, Plan plan, EstadoSuscripcion estadoSuscripcion,
        OffsetDateTime vence) { }
