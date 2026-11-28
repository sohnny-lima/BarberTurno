package pe.barberturno.auth.google.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Datos requeridos para completar el registro de cliente mediante Google en una barbería (Caso B, V2-DA-128).
 * @param telefono teléfono del cliente de 9 dígitos peruanos
 * @param aceptaPrivacidad consentimiento expreso de la política de privacidad
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record RegistroGoogleDto(
        @NotBlank(message = "El teléfono es obligatorio.")
        @Pattern(regexp = "^[0-9]{9}$", message = "El teléfono debe tener 9 dígitos.")
        String telefono,

        @AssertTrue(message = "Debe aceptar la política de privacidad.")
        boolean aceptaPrivacidad
) {
}
