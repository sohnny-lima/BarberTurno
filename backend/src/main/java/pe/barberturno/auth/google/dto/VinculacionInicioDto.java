package pe.barberturno.auth.google.dto;

import java.util.Objects;

/**
 * Respuesta con la URL de redirección hacia el proveedor OAuth2 para iniciar vinculación (V2-DA-128).
 * @param url ruta relativa autorizada para comenzar el flujo OAuth2
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record VinculacionInicioDto(String url) {

    /**
     * Valida que la URL relativa no sea nula.
     * @param url ruta de autorización OAuth2 no nula
     */
    public VinculacionInicioDto {
        Objects.requireNonNull(url, "url");
    }
}
