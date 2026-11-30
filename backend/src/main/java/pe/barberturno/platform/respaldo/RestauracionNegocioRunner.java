package pe.barberturno.platform.respaldo;

import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Ejecutor por línea de órdenes para restaurar un negocio desde un archivo JSON de exportación
 * exclusivamente bajo el perfil {@code restauracion} (V2-DA-158, V2-DA-163).
 * <p>
 * Uso operativo con el negocio previamente <strong>suspendido</strong> desde la administración
 * de plataforma antes de restaurar:
 * <pre>{@code
 * java -jar app.jar --spring.profiles.active=prod,restauracion --server.address=127.0.0.1 --server.port=0 --barberturno.restauracion.archivo=… --barberturno.restauracion.confirmar-slug=…
 * }</pre>
 * Los argumentos de servidor explícitos prevalecen sobre {@code SERVER_PORT} y {@code SERVER_ADDRESS} heredados del
 * entorno (Azure), así que el proceso nunca compite con la aplicación principal ni se expone.
 * Si faltan las propiedades {@code barberturno.restauracion.archivo} o
 * {@code barberturno.restauracion.confirmar-slug}, omite la operación sin efecto. Cuando ambas
 * están presentes, ejecuta la restauración, registra únicamente los recuentos por tabla o la clase
 * del fallo sin exponer datos personales y cierra la aplicación con
 * {@code SpringApplication.exit(contexto, () -> codigo)} y {@code System.exit(codigo)}
 * ({@code 0} si terminó con éxito, {@code 1} si falló).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
@Profile("restauracion")
public class RestauracionNegocioRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(RestauracionNegocioRunner.class);

    private final RestauracionNegocioService servicio;
    private final ConfigurableApplicationContext contexto;
    private final String archivo;
    private final String confirmarSlug;

    /**
     * Construye el ejecutor con el servicio transaccional de restauración, el contexto de la aplicación
     * para su cierre ordenado y las propiedades de línea de órdenes.
     *
     * @param servicio servicio que ejecuta la restauración con el rol propietario
     * @param contexto contexto configurable de Spring que se cerrará al concluir la operación
     * @param archivo ruta del archivo JSON a restaurar ({@code barberturno.restauracion.archivo})
     * @param confirmarSlug {@code slug} de confirmación ({@code barberturno.restauracion.confirmar-slug})
     */
    @Autowired
    public RestauracionNegocioRunner(RestauracionNegocioService servicio,
            ConfigurableApplicationContext contexto,
            @Value("${barberturno.restauracion.archivo:}") String archivo,
            @Value("${barberturno.restauracion.confirmar-slug:}") String confirmarSlug) {
        this.servicio = servicio;
        this.contexto = contexto;
        this.archivo = archivo;
        this.confirmarSlug = confirmarSlug;
    }

    /**
     * Construye el ejecutor sin contexto de aplicación explícito para invocaciones directas.
     *
     * @param servicio servicio que ejecuta la restauración con el rol propietario
     * @param archivo ruta del archivo JSON a restaurar ({@code barberturno.restauracion.archivo})
     * @param confirmarSlug {@code slug} de confirmación ({@code barberturno.restauracion.confirmar-slug})
     */
    public RestauracionNegocioRunner(RestauracionNegocioService servicio,
            String archivo,
            String confirmarSlug) {
        this(servicio, null, archivo, confirmarSlug);
    }

    /**
     * Ejecuta la restauración del negocio cuando las dos propiedades requeridas están presentes,
     * registra el resultado sin incluir datos personales y cierra la aplicación con código {@code 0}
     * si terminó con éxito o {@code 1} si falló.
     *
     * @param args argumentos de arranque de la aplicación
     */
    @Override
    public void run(ApplicationArguments args) {
        if (archivo == null || archivo.isBlank() || confirmarSlug == null || confirmarSlug.isBlank()) {
            LOG.warn("Propiedades barberturno.restauracion.archivo o barberturno.restauracion.confirmar-slug "
                    + "ausentes: se omite la restauración.");
            return;
        }
        String slug = confirmarSlug.trim();
        try {
            Map<String, Integer> recuentos = servicio.restaurar(Path.of(archivo.trim()), slug);
            LOG.info("Restauración completada para slug={} recuentos={}", slug, recuentos);
            salir(0);
        } catch (Exception e) {
            LOG.error("Fallo en la restauración para slug={} causa={}", slug, e.getClass().getSimpleName());
            salir(1);
        }
    }

    /**
     * Cierra el contexto de Spring mediante {@link SpringApplication#exit} y finaliza el proceso
     * invocando {@link #terminarProceso(int)}.
     * Se define como {@code protected} para que las pruebas puedan interceptar la salida sin matar la JVM.
     *
     * @param codigo código de salida ({@code 0} en caso de éxito, {@code 1} en caso de error)
     */
    protected void salir(int codigo) {
        int codigoSalida = contexto != null
                ? SpringApplication.exit(contexto, () -> codigo)
                : codigo;
        terminarProceso(codigoSalida);
    }

    /**
     * Termina la máquina virtual de Java con el código indicado.
     * Se separa en un método {@code protected} para que las pruebas puedan verificar el cierre real
     * del {@link ConfigurableApplicationContext} sin ejecutar {@link System#exit(int)}.
     *
     * @param codigo código numérico de salida del proceso
     */
    protected void terminarProceso(int codigo) {
        System.exit(codigo);
    }
}
