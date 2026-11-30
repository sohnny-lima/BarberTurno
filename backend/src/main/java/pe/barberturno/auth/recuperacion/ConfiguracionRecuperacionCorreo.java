package pe.barberturno.auth.recuperacion;

import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Selecciona un único transporte y un ejecutor acotado para los envíos posteriores al commit.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CorreoPropiedades.class)
public class ConfiguracionRecuperacionCorreo {
    /**
     * Configuración sin estado: Spring la instancia para registrar el transporte, los ejecutores y sus
     * condiciones de activación por propiedades.
     */
    public ConfiguracionRecuperacionCorreo() { }

    /**
     * Construye la salida SMTP cuando el host se configuró explícitamente.
     * @param remitente cliente SMTP autoconfigurado
     * @param propiedades direcciones del enlace y del remitente
     * @return adaptador SMTP de texto plano
     */
    @Bean
    @Conditional(SmtpConfigurado.class)
    EnvioCorreo correoSmtp(JavaMailSender remitente, CorreoPropiedades propiedades) {
        return new CorreoSmtp(remitente, propiedades.remitente());
    }

    /**
     * Activa el buzón local solo cuando no hay SMTP y se indicó un directorio.
     * @param propiedades configuración local del buzón
     * @return adaptador que crea archivos de texto
     */
    @Bean
    @Conditional(BuzonLocalConfigurado.class)
    EnvioCorreo correoBuzonLocal(CorreoPropiedades propiedades) {
        return new CorreoBuzonLocal(Path.of(propiedades.buzonLocal()));
    }

    /**
     * Proporciona un transporte explícito que no entrega correo si no se configuró otro.
     * @return adaptador sin transporte externo ni persistencia del mensaje
     */
    @Bean
    @ConditionalOnMissingBean(EnvioCorreo.class)
    EnvioCorreo correoNoConfigurado() {
        return new CorreoNoConfigurado();
    }

    static boolean smtpDisponible(String host) {
        return host != null && !host.isBlank();
    }

    static boolean buzonDisponible(String host, String buzon) {
        return !smtpDisponible(host) && buzon != null && !buzon.isBlank();
    }

    /**
     * Crea el ejecutor dedicado a la entrega de correos posterior al commit, para que no alargue la petición ni la
     * transacción; solo lo usan los enlaces ya emitidos, nunca las solicitudes.
     * @return ejecutor de un hilo con cola acotada y nombre identificable
     */
    @Bean(name = "recuperacionExecutor")
    ThreadPoolTaskExecutor recuperacionExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("correo-recuperacion-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    /**
     * Crea la cola propia de las solicitudes, separada de la de entrega: una avalancha de solicitudes (incluso de
     * correos inexistentes) no puede llenar la cola de envíos y perder el correo de un enlace ya emitido
     * (hallazgo de Codex 174).
     * @return ejecutor de un hilo con cola acotada; si se llena, la solicitud se descarta en silencio
     */
    @Bean(name = "recuperacionSolicitudesExecutor")
    ThreadPoolTaskExecutor recuperacionSolicitudesExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("solicitud-recuperacion-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    static final class SmtpConfigurado implements Condition {
        /**
         * Selecciona SMTP solo ante un host explícito no vacío.
         * @param contexto entorno de propiedades de Spring
         * @param metadata metadatos de la definición condicional
         * @return true cuando existe un host SMTP utilizable
         */
        @Override
        public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadata) {
            String host = contexto.getEnvironment().getProperty("spring.mail.host", "");
            return smtpDisponible(host);
        }
    }

    static final class BuzonLocalConfigurado implements Condition {
        /**
         * Selecciona buzón local solo sin SMTP y con directorio explícito.
         * @param contexto entorno de propiedades de Spring
         * @param metadata metadatos de la definición condicional
         * @return true cuando debe activarse el buzón de archivos
         */
        @Override
        public boolean matches(ConditionContext contexto, AnnotatedTypeMetadata metadata) {
            String host = contexto.getEnvironment().getProperty("spring.mail.host", "");
            String buzon = contexto.getEnvironment().getProperty("barberturno.correo.buzon-local", "");
            return buzonDisponible(host, buzon);
        }
    }
}
