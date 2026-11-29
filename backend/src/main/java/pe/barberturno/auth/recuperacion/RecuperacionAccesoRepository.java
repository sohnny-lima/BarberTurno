package pe.barberturno.auth.recuperacion;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;

/**
 * Persistencia global de capacidades de recuperación, sin ámbito de negocio ni RLS.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public interface RecuperacionAccesoRepository extends JpaRepository<RecuperacionAcceso, Long> {
    /**
     * Busca una capacidad por su SHA-256 sin bloquearla para la validación de solo lectura.
     * @param tokenHash SHA-256 hexadecimal del token presentado
     * @return capacidad opcional, vacía si no existe
     */
    Optional<RecuperacionAcceso> findByTokenHash(String tokenHash);

    /**
     * Obtiene solo la identidad de la cuenta para respetar el orden de bloqueos usuario y después capacidad.
     * No carga la entidad de recuperación antes de adquirir su bloqueo.
     * @param tokenHash SHA-256 hexadecimal del token presentado
     * @return identidad de la cuenta propietaria o vacío si el hash no existe
     */
    @Query("select r.usuario.id from RecuperacionAcceso r where r.tokenHash = :tokenHash")
    Optional<Long> buscarUsuarioIdPorTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Bloquea una capacidad para serializar su consumo de un solo uso.
     * @param tokenHash SHA-256 hexadecimal del token presentado
     * @return capacidad con la cuenta cargada o vacío si no existe
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RecuperacionAcceso r join fetch r.usuario where r.tokenHash = :tokenHash")
    Optional<RecuperacionAcceso> bloquearPorTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Cuenta todas las solicitudes creadas desde el límite horario, usadas o no.
     * @param usuarioId identidad global de la cuenta
     * @param desde inicio inclusivo del intervalo
     * @return solicitudes dentro de la hora móvil
     */
    long countByUsuario_IdAndCreadoEnGreaterThanEqual(Long usuarioId, Instant desde);

    /**
     * Invalida en bloque las capacidades sin consumir de la cuenta.
     * @param usuarioId identidad global propietaria
     * @param instante hora del reloj usada como marca de consumo
     * @return cantidad de capacidades invalidadas
     */
    @Modifying
    @Query("update RecuperacionAcceso r set r.usadoEn = :instante "
            + "where r.usuario.id = :usuarioId and r.usadoEn is null")
    int invalidarPendientes(@Param("usuarioId") Long usuarioId, @Param("instante") Instant instante);
}
