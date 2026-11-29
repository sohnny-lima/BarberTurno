package pe.barberturno.billing.dto;

import jakarta.validation.constraints.*;

/**
 * Alta global del dueño con aceptación explícita de términos y privacidad.
 * @param nombreNegocio nombre público del negocio
 * @param slug ruta pública canónica editable
 * @param nombre nombre de la persona responsable
 * @param correo correo normalizado al guardar
 * @param telefono teléfono opcional de nueve dígitos
 * @param password contraseña sometida a la política RN-25
 * @param aceptaTerminos aceptación obligatoria de términos y privacidad
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record RegistroNegocioDto(@NotBlank @Size(max = 100) String nombreNegocio,
        @NotBlank @Size(max = 40) @Pattern(regexp = "[a-z0-9](-?[a-z0-9])*") String slug,
        @NotBlank @Size(max = 100) String nombre, @NotBlank @Email @Size(max = 254) String correo,
        @Pattern(regexp = "[0-9]{9}") String telefono, @NotBlank String password,
        @NotNull @AssertTrue Boolean aceptaTerminos) {
    /** @return descripción sin reproducir datos personales ni la contraseña */
    @Override public String toString() { return "RegistroNegocioDto[datos omitidos]"; }
}
