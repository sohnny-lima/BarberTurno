package pe.barberturno.auth.recuperacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Capacidad presentada para comprobar su vigencia sin modificarla.
 * @param token secreto aleatorio codificado en Base64URL sin relleno
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record ValidarRecuperacionDto(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {
}
