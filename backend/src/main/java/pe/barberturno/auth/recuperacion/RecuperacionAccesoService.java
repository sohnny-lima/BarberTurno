package pe.barberturno.auth.recuperacion;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.auth.PoliticaPassword;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.error.ManejadorErrores.ErrorCampo;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Emite capacidades de un solo uso, limita solicitudes y revoca sesiones al restablecer credenciales.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
public class RecuperacionAccesoService {
    private static final Duration VIGENCIA = Duration.ofMinutes(30);
    private static final Duration VENTANA_SOLICITUDES = Duration.ofHours(1);
    private static final int MAX_SOLICITUDES = 3;
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final PoliticaPassword POLITICA = new PoliticaPassword();
    private final UsuarioRepository usuarios;
    private final RecuperacionAccesoRepository recuperaciones;
    private final PasswordEncoder passwords;
    private final Clock reloj;
    private final ApplicationEventPublisher eventos;

    /**
     * Recibe acceso global a cuentas, capacidades, BCrypt y el reloj inyectado.
     * @param usuarios cuentas globales que se bloquean al emitir o consumir capacidades
     * @param recuperaciones persistencia global de hashes de un solo uso
     * @param passwords codificador BCrypt configurado por la aplicación
     * @param reloj fuente única de instantes de negocio
     * @param eventos publicador que difiere la entrega hasta el commit
     */
    public RecuperacionAccesoService(UsuarioRepository usuarios, RecuperacionAccesoRepository recuperaciones,
            PasswordEncoder passwords, Clock reloj, ApplicationEventPublisher eventos) {
        this.usuarios = usuarios;
        this.recuperaciones = recuperaciones;
        this.passwords = passwords;
        this.reloj = reloj;
        this.eventos = eventos;
    }

    /**
     * Solicita un enlace de forma silenciosa; la entrega se agenda después del commit y fuera de la petición.
     * Las cuentas inexistentes, inactivas y las solicitudes sobre el límite no producen eventos.
     * @param correo dirección validada por el DTO
     * @throws NegocioException si la persistencia impide completar la operación
     */
    @Transactional
    public void solicitar(String correo) {
        String normalizado = correo.toLowerCase(Locale.ROOT);
        var usuario = usuarios.bloquearPorCorreo(normalizado).filter(Usuario::isActivo).orElse(null);
        if (usuario == null) return;

        var ahora = reloj.instant();
        if (recuperaciones.countByUsuario_IdAndCreadoEnGreaterThanEqual(
                usuario.getId(), ahora.minus(VENTANA_SOLICITUDES)) >= MAX_SOLICITUDES) {
            return;
        }

        recuperaciones.invalidarPendientes(usuario.getId(), ahora);
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = hash(token);
        recuperaciones.save(new RecuperacionAcceso(usuario, hash, ahora, ahora.plus(VIGENCIA)));
        eventos.publishEvent(new EnvioRecuperacionEvent(usuario.getCorreo(), token));
    }

    /**
     * Comprueba que el token exista, no se haya usado ni vencido y su cuenta siga activa.
     * @param token secreto en Base64URL recibido por HTTPS
     * @throws NegocioException con ENLACE_NO_VALIDO si la capacidad no se puede utilizar
     */
    @Transactional(readOnly = true)
    public void validar(String token) {
        var ahora = reloj.instant();
        recuperaciones.findByTokenHash(hash(token))
                .filter(r -> r.getUsadoEn() == null && r.getExpiraEn().isAfter(ahora)
                        && r.getUsuario().isActivo())
                .orElseThrow(this::enlaceNoValido);
    }

    /**
     * Consume una capacidad bajo bloqueos ordenados de usuario y token, actualiza BCrypt y revoca sesiones.
     * @param datos token de un solo uso y nueva contraseña
     * @throws NegocioException si el enlace es inválido o la contraseña incumple RN-25
     */
    @Transactional
    public void confirmar(ConfirmarRecuperacionDto datos) {
        String tokenHash = hash(datos.token());
        var referencia = recuperaciones.findByTokenHash(tokenHash).orElseThrow(this::enlaceNoValido);
        long usuarioId = referencia.getUsuario().getId();
        Usuario usuario = usuarios.bloquearPorId(usuarioId).filter(Usuario::isActivo)
                .orElseThrow(this::enlaceNoValido);
        var recuperacion = recuperaciones.bloquearPorTokenHash(tokenHash)
                .filter(r -> r.getUsuario().getId().equals(usuarioId))
                .orElseThrow(this::enlaceNoValido);
        var ahora = reloj.instant();
        if (recuperacion.getUsadoEn() != null || !recuperacion.getExpiraEn().isAfter(ahora)
                || !usuario.isActivo()) {
            throw enlaceNoValido();
        }
        validarPassword(datos.password());
        usuario.cambiarPassword(passwords.encode(datos.password()), false, ahora);
        usuario.registrarAccesoCorrecto(ahora);
        recuperacion.marcarUsado(ahora);
        recuperaciones.invalidarPendientes(usuarioId, ahora);
    }

    private void validarPassword(String password) {
        var errores = POLITICA.validar(password).stream()
                .map(incumplimiento -> new ErrorCampo("password", switch (incumplimiento) {
                    case OBLIGATORIA -> "La contraseña nueva es obligatoria.";
                    case LONGITUD -> "Debe tener entre 8 y 72 caracteres.";
                    case BYTES_UTF8 -> "Debe ocupar como máximo 72 bytes UTF-8.";
                    case LETRA -> "Debe incluir al menos una letra.";
                    case DIGITO -> "Debe incluir al menos un dígito.";
                })).toList();
        if (!errores.isEmpty()) {
            throw new NegocioException("Revise la contraseña nueva.", errores);
        }
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException excepcion) {
            throw new IllegalStateException("SHA-256 no está disponible.", excepcion);
        }
    }

    private NegocioException enlaceNoValido() {
        return new NegocioException(ErrorCodigo.ENLACE_NO_VALIDO, "Enlace no válido");
    }
}
