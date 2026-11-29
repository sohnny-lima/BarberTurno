package pe.barberturno.billing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Alta de un negocio nuevo desde una cuenta ya autenticada.
 * @param nombreNegocio nombre público del negocio
 * @param slug ruta pública canónica editable
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record NuevoNegocioDto(@NotBlank @Size(max = 100) String nombreNegocio,
        @NotBlank @Size(max = 40) @Pattern(regexp = "[a-z0-9](-?[a-z0-9])*") String slug) { }
