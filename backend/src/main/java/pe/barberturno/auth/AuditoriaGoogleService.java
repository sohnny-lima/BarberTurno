package pe.barberturno.auth;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra eventos de vinculación externa en la auditoría de plataforma (V2-DA-128).
 * Inserta de forma atómica VINCULAR_GOOGLE asignando el usuario como actor y objetivo sin negocio.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Service
public class AuditoriaGoogleService {

    private final EntityManager entidades;
    private final Clock clock;

    /**
     * Construye el servicio inyectando el gestor de entidades y el reloj de negocio.
     * @param entidades sesión de persistencia para operaciones nativas
     * @param clock fuente única de instantes de negocio
     */
    public AuditoriaGoogleService(EntityManager entidades, Clock clock) {
        this.entidades = Objects.requireNonNull(entidades, "entidades");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Registra la acción VINCULAR_GOOGLE para el usuario indicado como actor y objetivo.
     * @param usuarioId identificador de la cuenta vinculada
     */
    @Transactional
    public void auditarVinculacion(long usuarioId) {
        entidades.createNativeQuery("""
                insert into auditoria_plataforma(actor_id, accion, negocio_id, objetivo_id, creado_en)
                values (:actor, 'VINCULAR_GOOGLE', null, :objetivo, :ahora)
                """)
                .setParameter("actor", usuarioId)
                .setParameter("objetivo", usuarioId)
                .setParameter("ahora", clock.instant())
                .executeUpdate();
    }
}
