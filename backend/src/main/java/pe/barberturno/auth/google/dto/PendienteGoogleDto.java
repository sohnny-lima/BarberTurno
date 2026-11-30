package pe.barberturno.auth.google.dto;

import java.util.Objects;

/**
 * Datos públicos de una operación federada pendiente presentada en la SPA (V2-DA-128).
 * Nunca expone tokens, sub ni claves internas.
 * @param tipo estado pendiente (REGISTRO, VINCULAR_CONTRASENA o VINCULAR_SESION)
 * @param correo correo verificado provisto por Google
 * @param nombre nombre visible informado por Google
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record PendienteGoogleDto(String tipo, String correo, String nombre) {

    /**
     * Valida que los datos obligatorios no sean nulos.
     * @param tipo tipo de pendiente no nulo
     * @param correo correo validado no nulo
     * @param nombre nombre informado no nulo
     */
    public PendienteGoogleDto {
        Objects.requireNonNull(tipo, "tipo");
        Objects.requireNonNull(correo, "correo");
        Objects.requireNonNull(nombre, "nombre");
    }
}
