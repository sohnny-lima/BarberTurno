package pe.barberturno.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.core.annotation.Order;

/**
 * Completa la cuenta configurada como ADMIN_PLATAFORMA antes de la demo.
 * Solo acredita propiedad cuando se configura explícitamente un negocio inicial.
 * No admite claves predeterminadas (arquitectura §7.1, V2-DA-25).
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Component
@Order(0)
// En una restauración no se crea ni acredita ninguna cuenta antes de validar el archivo (revisión Codex 180-A2).
@org.springframework.context.annotation.Profile("!restauracion")
public class AdminInicialRunner implements ApplicationRunner {
    private final AuthService auth;
    private final pe.barberturno.common.tenancy.EjecutorEnNegocio ejecutor;
    private final String slug;
    private final String correo;
    private final String password;
    private final String nombre;

    /**
     * Recibe servicio y configuración externa de la cuenta inicial, sin incluir sus valores en logs.
     * @param ejecutor delimita el negocio antes de la transacción de alta
     * @param slug negocio inicial explícito; vacío crea solo la identidad global
     * @param auth servicio no nulo de identidad y revalidación
     * @param correo correo inicial configurado; vacío indica configuración incompleta
     * @param password contraseña inicial configurada; vacía omite la cuenta, nunca se registra
     * @param nombre nombre inicial configurado; vacío omite la cuenta
     */
    public AdminInicialRunner(AuthService auth, pe.barberturno.common.tenancy.EjecutorEnNegocio ejecutor,
            @Value("${barberturno.tenancy.negocio-inicial-slug:}") String slug,
            @Value("${barberturno.admin.correo:}") String correo,
            @Value("${barberturno.admin.password:}") String password,
            @Value("${barberturno.admin.nombre:}") String nombre) {
        this.auth = auth;
        this.ejecutor = ejecutor;
        this.slug = slug;
        this.correo = correo;
        this.password = password;
        this.nombre = nombre;
    }

    /**
     * Solicita la creación o acreditación idempotente de la cuenta inicial; omite si faltan valores
     * configurados. Sin slug no consulta negocios ni crea membresías.
     * @param args argumentos no nulos de arranque proporcionados por Spring
     * @throws IllegalStateException si hay una transacción abierta o no existe el negocio explícito
     */
    @Override
    public void run(ApplicationArguments args) {
        if (correo.isBlank() || password.isBlank() || nombre.isBlank()) return;
        if (slug.isBlank()) {
            ejecutor.ejecutarSinNegocio(() -> { auth.crearAdminInicial(correo, password, nombre); return null; });
            return;
        }
        ejecutor.ejecutar(slug, () -> { auth.crearAdminInicial(correo, password, nombre); return null; });
    }
}
