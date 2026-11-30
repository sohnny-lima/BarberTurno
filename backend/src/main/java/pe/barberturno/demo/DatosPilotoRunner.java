package pe.barberturno.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pe.barberturno.common.tenancy.EjecutorEnNegocio;

/**
 * Ejecuta en el arranque la carga idempotente de Barbería Elegant y Barbería Kusi
 * exclusivamente cuando está activo el perfil {@code piloto} y no {@code prod} (V2-DA-152).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Component
@Profile("piloto & !prod")
@Order(102)
public class DatosPilotoRunner implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DatosPilotoRunner.class);

    private final DatosPilotoService datos;
    private final EjecutorEnNegocio ejecutor;
    private final String password;

    /**
     * Recibe el servicio transaccional del piloto, el delimitador de contexto por negocio
     * y la contraseña externa {@code BT_PILOTO_PASSWORD}.
     *
     * @param datos servicio de carga idempotente del escenario piloto
     * @param ejecutor delimitador del contexto de negocio antes de abrir cada transacción
     * @param password valor externo de {@code BT_PILOTO_PASSWORD}; vacío omite la carga
     */
    public DatosPilotoRunner(DatosPilotoService datos, EjecutorEnNegocio ejecutor,
            @Value("${BT_PILOTO_PASSWORD:}") String password) {
        this.datos = datos;
        this.ejecutor = ejecutor;
        this.password = password;
    }

    /**
     * Prepara los dos negocios y sus cuentas globales y completa cada ámbito en transacciones separadas.
     * Si {@code BT_PILOTO_PASSWORD} está vacía o en blanco, omite la carga sin error.
     *
     * @param args argumentos del arranque de Spring Boot
     * @throws IllegalStateException si la contraseña incumple RN-25 o falta cupo en algún negocio
     */
    @Override
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) {
            LOG.warn("Falta BT_PILOTO_PASSWORD: se omiten los datos del escenario piloto.");
            return;
        }
        datos.preparar(password);
        ejecutor.ejecutar(DatosPilotoService.SLUG_ELEGANT, () -> {
            datos.completarElegant();
            return null;
        });
        ejecutor.ejecutar(DatosPilotoService.SLUG_KUSI, () -> {
            datos.completarKusi();
            return null;
        });
    }
}
