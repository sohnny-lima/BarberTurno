package pe.barberturno.auth.google.dto;

/**
 * Proveedores de autenticación federada disponibles en el servidor (V2-DA-128).
 * @param google true si el cliente de Google OAuth2 se encuentra configurado y activo
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record ProveedoresDto(boolean google) {
}
