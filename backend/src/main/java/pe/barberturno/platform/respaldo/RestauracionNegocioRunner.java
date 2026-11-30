package pe.barberturno.platform.respaldo;

import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Ejecutor por línea de órdenes para restaurar un negocio desde un archivo JSON de exportación
 * exclusivamente bajo el perfil {@code restauracion} (V2-DA-158).
 * Si faltan las propiedades {@code barberturno.restauracion.archivo} o
 * {@code barberturno.restauracion.confirmar-slug}, omite la operación sin efecto; cuando se
 * ejecutan, registra únicamente los recuentos por tabla sin exponer datos personales.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
@Profile("restauracion")
public class RestauracionNegocioRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(RestauracionNegocioRunner.class);

    private final RestauracionNegocioService servicio;
    private final String archivo;
    private final String confirmarSlug;

    /**
     * Recibe el servicio transaccional de restauración y las propiedades de línea de órdenes.
     *
     * @param servicio servicio que ejecuta la restauración con el rol propietario
     * @param archivo ruta del archivo JSON a restaurar ({@code barberturno.restauracion.archivo})
     * @param confirmarSlug {@code slug} de confirmación ({@code barberturno.restauracion.confirmar-slug})
     */
    public RestauracionNegocioRunner(RestauracionNegocioService servicio,
            @Value("${barberturno.restauracion.archivo:}") String archivo,
            @Value("${barberturno.restauracion.confirmar-slug:}") String confirmarSlug) {
        this.servicio = servicio;
        this.archivo = archivo;
        this.confirmarSlug = confirmarSlug;
    }

    /**
     * Ejecuta la restauración del negocio cuando las dos propiedades requeridas están presentes
     * e imprime los recuentos por tabla sin incluir datos personales.
     *
     * @param args argumentos de arranque de la aplicación
     * @throws IllegalArgumentException si el archivo, el formato o el {@code slug} de confirmación no son válidos
     * @throws IllegalStateException si la versión de esquema difiere, faltan cuentas o falla la transacción
     */
    @Override
    public void run(ApplicationArguments args) {
        if (archivo == null || archivo.isBlank() || confirmarSlug == null || confirmarSlug.isBlank()) {
            LOG.warn("Propiedades barberturno.restauracion.archivo o barberturno.restauracion.confirmar-slug "
                    + "ausentes: se omite la restauración.");
            return;
        }
        Map<String, Integer> recuentos = servicio.restaurar(Path.of(archivo.trim()), confirmarSlug.trim());
        LOG.info("Restauración completada para slug={} recuentos={}", confirmarSlug.trim(), recuentos);
    }
}
