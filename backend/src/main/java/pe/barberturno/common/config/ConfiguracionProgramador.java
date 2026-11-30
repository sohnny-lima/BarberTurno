package pe.barberturno.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Habilita la ejecución de tareas programadas ({@code @Scheduled}) en la aplicación salvo cuando
 * se arranca con el perfil {@code restauracion} (V2-DA-163).
 * Garantiza que durante una restauración lógica por línea de órdenes no se ejecute ningún trabajo
 * en segundo plano (colas de entrada o salida de WhatsApp ni turnos de IA).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Configuration
@EnableScheduling
@Profile("!restauracion")
public class ConfiguracionProgramador {

    /**
     * Crea la configuración que activa el programador de tareas fuera del perfil de restauración.
     */
    public ConfiguracionProgramador() {
    }
}
