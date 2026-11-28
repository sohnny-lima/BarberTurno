package pe.barberturno.auth.google.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Petición para vincular una cuenta existente mediante contraseña tradicional (Caso C, V2-DA-128).
 * @param password contraseña de la cuenta BarberTurno del mismo correo
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record VincularGoogleDto(
        @NotBlank(message = "La contraseña es obligatoria.")
        String password
) {
}
