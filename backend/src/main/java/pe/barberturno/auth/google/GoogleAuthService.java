package pe.barberturno.auth.google;

import java.time.Clock;
import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.auth.AuditoriaGoogleService;
import pe.barberturno.auth.AuthService;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.IdentidadExternaRepository;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.customers.Cliente;
import pe.barberturno.customers.ClienteRepository;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Lógica transaccional de vinculación y registro de usuarios mediante Google OAuth2 (V2-DA-127 y V2-DA-128).
 * Impide acceso o vinculación de administradores de plataforma y audita la acción VINCULAR_GOOGLE.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Service
public class GoogleAuthService {

    private static final Logger LOG = LoggerFactory.getLogger(GoogleAuthService.class);

    private final AuthService authService;
    private final UsuarioRepository usuarios;
    private final IdentidadExternaRepository identidades;
    private final ClienteRepository clientes;
    private final AuditoriaGoogleService auditoriaGoogle;
    private final Clock clock;

    /**
     * Construye el servicio inyectando repositorios y servicios de auditoría e identidad.
     * @param authService servicio de autenticación para validar credenciales y bloqueo RN-25
     * @param usuarios repositorio de identidades
     * @param identidades repositorio de identidades federadas externas
     * @param clientes repositorio de fichas locales
     * @param auditoriaGoogle auditor de plataforma para eventos de vinculación
     * @param clock reloj para instantes de negocio
     */
    public GoogleAuthService(AuthService authService, UsuarioRepository usuarios,
            IdentidadExternaRepository identidades, ClienteRepository clientes,
            AuditoriaGoogleService auditoriaGoogle, Clock clock) {
        this.authService = Objects.requireNonNull(authService, "authService");
        this.usuarios = Objects.requireNonNull(usuarios, "usuarios");
        this.identidades = Objects.requireNonNull(identidades, "identidades");
        this.clientes = Objects.requireNonNull(clientes, "clientes");
        this.auditoriaGoogle = Objects.requireNonNull(auditoriaGoogle, "auditoriaGoogle");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Vincula una cuenta existente con Google previa comprobación de contraseña tradicional (Caso C).
     * Reutiliza la misma lógica de intentos y bloqueo temporal RN-25 del login.
     * @param correo correo verificado de Google coincidente con la cuenta
     * @param password contraseña de la cuenta BarberTurno
     * @param sub identificador inmutable de Google
     * @return usuario autenticado y vinculado
     * @throws NegocioException si la contraseña es incorrecta, la cuenta está bloqueada o ya vinculada, o es ADMIN_PLATAFORMA
     */
    @Transactional(noRollbackFor = NegocioException.class)
    public Usuario vincularConPassword(String correo, String password, String sub) {
        Usuario usuario = authService.verificarCredenciales(correo, password);
        if (usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO,
                    "El administrador de plataforma no puede vincular con Google.");
        }
        if (identidades.findByUsuarioIdAndProveedor(usuario.getId(), "GOOGLE").isPresent()) {
            throw new NegocioException(ErrorCodigo.IDENTIDAD_YA_VINCULADA,
                    "La cuenta ya está vinculada a Google.");
        }
        if (identidades.findByProveedorAndSujeto("GOOGLE", sub).isPresent()) {
            throw new NegocioException(ErrorCodigo.IDENTIDAD_YA_VINCULADA,
                    "Esta identidad de Google ya está vinculada a otra cuenta.");
        }
        var ahora = clock.instant();
        identidades.saveAndFlush(new IdentidadExterna(usuario, "GOOGLE", sub, correo.toLowerCase(Locale.ROOT), ahora));
        auditoriaGoogle.auditarVinculacion(usuario.getId());
        LOG.info("Vinculación de cuenta Google exitosa para usuario id={}.", usuario.getId());
        return usuario;
    }

    /**
     * Confirma la vinculación de Google para una sesión activa iniciada desde el perfil (Caso D).
     * @param actorId identificador de la cuenta en sesión
     * @param sub identificador de Google retornado en el callback
     * @param correo correo del proveedor
     * @param pendienteUsuarioId usuario esperado en la cookie de inicio
     * @param pendienteTokenVersion versión del token esperada
     * @return usuario autenticado y vinculado
     * @throws NegocioException si la sesión cambió, la cuenta ya tiene Google, o la identidad pertenece a otro usuario
     */
    @Transactional
    public Usuario confirmarVinculacion(long actorId, String sub, String correo,
            Long pendienteUsuarioId, Integer pendienteTokenVersion) {
        Usuario usuario = usuarios.bloquearPorId(actorId).filter(Usuario::isActivo)
                .orElseThrow(() -> new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Sesión requerida."));
        if (usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO,
                    "El administrador de plataforma no puede vincular con Google.");
        }
        if (pendienteUsuarioId == null || pendienteUsuarioId != usuario.getId()
                || pendienteTokenVersion == null || pendienteTokenVersion != usuario.getTokenVersion()) {
            throw new NegocioException(ErrorCodigo.CONFLICTO,
                    "La sesión no coincide con la vinculación iniciada.");
        }
        if (identidades.findByUsuarioIdAndProveedor(usuario.getId(), "GOOGLE").isPresent()) {
            throw new NegocioException(ErrorCodigo.CONFLICTO,
                    "La cuenta ya está vinculada a Google.");
        }
        if (identidades.findByProveedorAndSujeto("GOOGLE", sub).isPresent()) {
            throw new NegocioException(ErrorCodigo.IDENTIDAD_YA_VINCULADA,
                    "Esta identidad de Google ya está vinculada.");
        }
        var ahora = clock.instant();
        identidades.saveAndFlush(new IdentidadExterna(usuario, "GOOGLE", sub, correo.toLowerCase(Locale.ROOT), ahora));
        auditoriaGoogle.auditarVinculacion(usuario.getId());
        LOG.info("Confirmación de vinculación Google exitosa para usuario id={}.", usuario.getId());
        return usuario;
    }

    /**
     * Crea en una transacción atómica la cuenta sin contraseña, la ficha local del cliente y la identidad externa (Caso B).
     * @param nombre nombre proporcionado por Google
     * @param correo correo verificado provisto por Google
     * @param telefono teléfono validado ingresado por el cliente
     * @param sub identificador inmutable de Google
     * @return usuario registrado
     * @throws NegocioException si el correo o la identidad de Google ya se encuentran registrados
     */
    @Transactional
    public Usuario registrarCliente(String nombre, String correo, String telefono, String sub) {
        String correoNorm = correo.toLowerCase(Locale.ROOT);
        if (usuarios.findByCorreo(correoNorm).isPresent()) {
            throw new NegocioException(ErrorCodigo.CORREO_DUPLICADO, "El correo ya está registrado.");
        }
        if (identidades.findByProveedorAndSujeto("GOOGLE", sub).isPresent()) {
            throw new NegocioException(ErrorCodigo.IDENTIDAD_YA_VINCULADA, "Esta identidad de Google ya está registrada.");
        }
        var ahora = clock.instant();
        Usuario usuario = usuarios.saveAndFlush(Usuario.crearClienteSinPassword(nombre, correoNorm, telefono, ahora, ahora));
        clientes.saveAndFlush(new Cliente(usuario, ahora));
        identidades.saveAndFlush(new IdentidadExterna(usuario, "GOOGLE", sub, correoNorm, ahora));
        LOG.info("Registro de cliente con Google exitoso para usuario id={}.", usuario.getId());
        return usuario;
    }
}
