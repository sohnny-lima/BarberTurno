package pe.barberturno.auth.recuperacion;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Correo solicitado para una recuperación sin revelar si existe una cuenta.
 * @param correo correo válido de hasta 254 caracteres
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record SolicitarRecuperacionDto(
        @NotBlank @Email @Size(max = 254) String correo) {
}
