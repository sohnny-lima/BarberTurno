package pe.barberturno.scheduling;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.scheduling.dto.BarberoDto;
import pe.barberturno.users.Rol;

/**
 * Foto del profesional en /api/barberos/{id}/foto: lectura pública y cambios ADMIN con CSRF (V2-DA-179).
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@RestController
@RequestMapping("/api/barberos/{id}/foto")
public class BarberoFotoController {
    private final BarberoFotoService fotos;
    private final ProcesadorFoto procesador;

    /**
     * Separa el tratamiento de la imagen, que no necesita transacción, de su persistencia.
     * @param fotos lectura y cambio de la foto vigente
     * @param procesador validación y conversión de la imagen recibida
     */
    public BarberoFotoController(BarberoFotoService fotos, ProcesadorFoto procesador) {
        this.fotos = fotos;
        this.procesador = procesador;
    }

    /**
     * GET público. Con la versión vigente en {@code v} el navegador la reutiliza una hora; después, o
     * sin esa versión, la revalida con su ETag (304 si no cambió). El plazo es corto y solo en la caché
     * del navegador para que una foto retirada deje de verse pronto (V2-DA-181). La de un perfil
     * inactivo, visible solo para ADMIN, no se guarda.
     * @param id perfil solicitado
     * @param v versión que el cliente conoce por el listado; opcional
     * @param actual identidad revalidada o null sin sesión
     * @return imagen JPEG con su política de caché
     * @throws NegocioException si no hay foto visible en esta barbería (NO_ENCONTRADO, 404)
     */
    @GetMapping
    public ResponseEntity<byte[]> ver(@PathVariable long id, @RequestParam(required = false) String v,
            @AuthenticationPrincipal UsuarioAutenticado actual) {
        var foto = fotos.buscar(id, actual != null && actual.rol() == Rol.ADMIN)
                .orElseThrow(() -> new NegocioException(ErrorCodigo.NO_ENCONTRADO, "El perfil no tiene foto."));
        CacheControl cache = CacheControl.noCache();
        if (!foto.activo()) cache = CacheControl.noStore();
        else if (foto.version().equals(v)) cache = CacheControl.maxAge(Duration.ofHours(1)).cachePrivate();
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(cache)
                .eTag(foto.version()).body(foto.contenido());
    }

    /**
     * PUT solo ADMIN con CSRF; sustituye la foto y responde 200.
     * @param id perfil que se edita
     * @param cuerpo JPEG recibido; se lee hasta el límite aunque la cabecera declare otro tamaño
     * @return perfil con la versión nueva
     * @throws IOException si se interrumpe la lectura de la petición
     * @throws NegocioException si la imagen no es válida (VALIDACION, 400) o falta el perfil (404)
     */
    @PutMapping(consumes = MediaType.IMAGE_JPEG_VALUE)
    public BarberoDto guardar(@PathVariable long id, InputStream cuerpo) throws IOException {
        return fotos.guardar(id, procesador.procesar(cuerpo.readNBytes(ProcesadorFoto.MAXIMO_RECIBIDO + 1)));
    }

    /**
     * DELETE solo ADMIN con CSRF; responde 200 también si el perfil ya no tenía foto.
     * @param id perfil que se edita
     * @return perfil sin foto
     * @throws NegocioException si el perfil no existe en esta barbería (NO_ENCONTRADO, 404)
     */
    @DeleteMapping
    public BarberoDto quitar(@PathVariable long id) { return fotos.quitar(id); }
}
