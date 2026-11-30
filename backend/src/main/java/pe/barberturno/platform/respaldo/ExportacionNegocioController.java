package pe.barberturno.platform.respaldo;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;

/**
 * Endpoint exclusivo de {@code ADMIN_PLATAFORMA} para descargar la exportación lógica JSON
 * de un negocio ({@code GET /api/plataforma/negocios/{id}/exportacion}, V2-DA-157).
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
@RequestMapping("/api/plataforma/negocios")
public class ExportacionNegocioController {

    private final ExportacionNegocioService exportaciones;

    /**
     * Conecta la ruta de plataforma con el servicio transaccional de exportación lógica.
     *
     * @param exportaciones servicio que audita y construye la instantánea del negocio
     */
    public ExportacionNegocioController(ExportacionNegocioService exportaciones) {
        this.exportaciones = exportaciones;
    }

    /**
     * Descarga el archivo JSON {@code negocio-{slug}-{fecha}.json} con {@code Cache-Control: no-store}
     * y registra la acción {@code EXPORTAR_NEGOCIO} en la auditoría de plataforma.
     *
     * @param id identificador del negocio a exportar
     * @param actor administrador de plataforma autenticado
     * @return respuesta HTTP 200 con el adjunto JSON en UTF-8
     * @throws NegocioException si el actor no es administrador de plataforma (403) o el negocio no existe (404)
     */
    @GetMapping("/{id}/exportacion")
    public ResponseEntity<byte[]> exportar(@PathVariable long id,
          @AuthenticationPrincipal UsuarioAutenticado actor) {
        var archivo = exportaciones.exportar(id, actor);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(archivo.nombreArchivo()).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(archivo.contenido());
    }
}
