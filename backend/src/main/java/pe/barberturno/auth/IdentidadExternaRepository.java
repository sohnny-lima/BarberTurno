package pe.barberturno.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repositorio JPA para persistencia de identidades externas federadas (V2-DA-127).
 * Superficie acotada para consultas de plataforma sin RLS.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Repository
public interface IdentidadExternaRepository extends JpaRepository<IdentidadExterna, Long> {

    /**
     * Busca la identidad vinculada según proveedor y sujeto externo.
     * @param proveedor identificador del proveedor (p. ej. GOOGLE)
     * @param sujeto identificador único del proveedor (claim sub)
     * @return identidad externa encontrada o vacía si no existe
     */
    Optional<IdentidadExterna> findByProveedorAndSujeto(String proveedor, String sujeto);

    /**
     * Busca la vinculación de un usuario específico con un proveedor determinado.
     * @param usuarioId identificador del usuario local
     * @param proveedor identificador del proveedor (p. ej. GOOGLE)
     * @return identidad externa vinculada o vacía
     */
    Optional<IdentidadExterna> findByUsuarioIdAndProveedor(Long usuarioId, String proveedor);

    /**
     * Comprueba si un sujeto ya se encuentra registrado con un proveedor.
     * @param proveedor identificador del proveedor
     * @param sujeto identificador único del proveedor
     * @return true si ya existe un registro con dicho proveedor y sujeto
     */
    boolean existsByProveedorAndSujeto(String proveedor, String sujeto);

    /**
     * Comprueba si un usuario ya posee una identidad vinculada con un proveedor.
     * @param usuarioId identificador del usuario local
     * @param proveedor identificador del proveedor
     * @return true si el usuario ya está vinculado a dicho proveedor
     */
    boolean existsByUsuarioIdAndProveedor(Long usuarioId, String proveedor);
}
