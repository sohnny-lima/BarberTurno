package pe.barberturno.auth.recuperacion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Token de recuperación y contraseña propuesta para completar el cambio.
 * @param token secreto aleatorio codificado en Base64URL sin relleno
 * @param password propuesta que valida la misma política RN-25 del cambio autenticado
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
public record ConfirmarRecuperacionDto(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
        String password) {
}
