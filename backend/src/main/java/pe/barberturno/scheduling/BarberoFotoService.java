package pe.barberturno.scheduling;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.tenancy.ProveedorNegocioActual;
import pe.barberturno.scheduling.ProcesadorFoto.FotoProcesada;
import pe.barberturno.scheduling.dto.BarberoDto;

/**
 * Guarda y sirve la foto de los perfiles (V2-DA-179). La imagen vive en su propia tabla para que los
 * listados y la agenda no carguen bytes; el perfil solo conoce la versión vigente.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Service
public class BarberoFotoService {
    private final BarberoService perfiles;
    private final BarberoRepository barberos;
    private final ProveedorNegocioActual negocio;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    /**
     * Foto vigente de un perfil.
     * @param contenido JPEG guardado
     * @param version versión que identifica el contenido
     * @param activo si el perfil se ofrece al público; uno inactivo solo lo ve la gestión
     * @author Sohnny Walter Lima Infanzón
     * @version 1.0
     */
    public record FotoVigente(byte[] contenido, String version, boolean activo) { }

    /**
     * Recibe el ámbito y el bloqueo común de los perfiles.
     * @param perfiles bloqueo y comprobación de ámbito del perfil gestionado
     * @param barberos persistencia de la versión
     * @param negocio ámbito de la petición, adicional a RLS
     * @param jdbc acceso a la tabla de imágenes dentro de la misma transacción
     * @param clock reloj del cambio
     */
    public BarberoFotoService(BarberoService perfiles, BarberoRepository barberos, ProveedorNegocioActual negocio,
            JdbcTemplate jdbc, Clock clock) {
        this.perfiles = perfiles;
        this.barberos = barberos;
        this.negocio = negocio;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Busca la foto en la barbería de la petición, sin distinguir por qué falta.
     * @param id perfil solicitado
     * @param admin permiso para ver también la de un perfil inactivo
     * @return foto vigente, o vacío si el perfil no existe aquí, no tiene foto o no es visible
     */
    @Transactional(readOnly = true)
    public Optional<FotoVigente> buscar(long id, boolean admin) {
        return jdbc.query("""
                SELECT f.contenido, b.foto_version, b.activo
                FROM barbero b JOIN barbero_foto f ON f.negocio_id = b.negocio_id AND f.barbero_id = b.id
                WHERE b.negocio_id = ? AND b.id = ? AND (b.activo OR ?)
                """, (fila, n) -> new FotoVigente(fila.getBytes(1), fila.getString(2), fila.getBoolean(3)),
                negocio.negocioActual().orElseThrow(), id, admin).stream().findFirst();
    }

    /**
     * Sustituye la foto y la versión del perfil en una sola transacción.
     * @param id perfil gestionado
     * @param foto imagen ya validada y rehecha por {@link ProcesadorFoto}
     * @return perfil con la versión nueva y contactos para ADMIN
     * @throws NegocioException si el perfil no existe o está fuera del ámbito (NO_ENCONTRADO)
     */
    @Transactional
    public BarberoDto guardar(long id, FotoProcesada foto) {
        var barbero = perfiles.bloquearGestionable(id);
        var ahora = clock.instant();
        jdbc.update("""
                INSERT INTO barbero_foto (barbero_id, contenido, actualizado_en) VALUES (?, ?, ?)
                ON CONFLICT (negocio_id, barbero_id)
                DO UPDATE SET contenido = excluded.contenido, actualizado_en = excluded.actualizado_en
                """, id, foto.contenido(), Timestamp.from(ahora));
        barbero.cambiarFoto(foto.version(), ahora);
        return BarberoDto.desde(barberos.saveAndFlush(barbero), true);
    }

    /**
     * Retira la foto; el perfil vuelve a mostrarse con sus iniciales. Repetirlo no cambia nada.
     * @param id perfil gestionado
     * @return perfil sin foto y con contactos para ADMIN
     * @throws NegocioException si el perfil no existe o está fuera del ámbito (NO_ENCONTRADO)
     */
    @Transactional
    public BarberoDto quitar(long id) {
        var barbero = perfiles.bloquearGestionable(id);
        int borradas = jdbc.update("DELETE FROM barbero_foto WHERE negocio_id = ? AND barbero_id = ?",
                negocio.negocioActual().orElseThrow(), id);
        if (borradas > 0) barbero.cambiarFoto(null, clock.instant());
        return BarberoDto.desde(barberos.saveAndFlush(barbero), true);
    }
}
