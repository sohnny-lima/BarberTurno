package pe.barberturno.platform.respaldo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import pe.barberturno.auth.AdminInicialRunner;

/**
 * Arranque completo con el perfil {@code restauracion} (revisión Codex 180): la aplicación levanta su contexto,
 * liga el servidor a 127.0.0.1, no registra tareas programadas ni el administrador inicial, y sin propiedades el
 * runner no restaura ni cierra el proceso.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"test", "restauracion"})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PerfilRestauracionIT {
    @Autowired ApplicationContext contexto;
    @Autowired Environment entorno;

    @Test
    void perfilRestauracion_arrancaSinTareasProgramadasNiAdministradorInicial_yEscuchaSoloEnLocal() {
        assertThat(contexto.getBeansOfType(RestauracionNegocioRunner.class)).hasSize(1);
        assertThat(contexto.getBeansOfType(AdminInicialRunner.class)).isEmpty();
        assertThat(contexto.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();
        assertThat(entorno.getProperty("server.address")).isEqualTo("127.0.0.1");
        assertThat(entorno.getProperty("barberturno.restauracion.archivo", "")).isEmpty();
    }
}
