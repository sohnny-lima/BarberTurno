package pe.barberturno.auth.google;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.auth.AuditoriaGoogleService;
import pe.barberturno.auth.AuthService;
import pe.barberturno.auth.IdentidadExterna;
import pe.barberturno.auth.IdentidadExternaRepository;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.auth.google.dto.ResultadoCallbackGoogle;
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

    private final pe.barberturno.common.security.LimitadorRegistro limitador;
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
     * @param limitador límite de intentos de registro por correo y por cuenta (V2-DA-155)
     */
    public GoogleAuthService(AuthService authService, UsuarioRepository usuarios,
            IdentidadExternaRepository identidades, ClienteRepository clientes,
            AuditoriaGoogleService auditoriaGoogle, Clock clock,
            pe.barberturno.common.security.LimitadorRegistro limitador) {
        this.limitador = limitador;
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
        if (pendienteUsuarioId == null || !Objects.equals(pendienteUsuarioId, usuario.getId())
                || pendienteTokenVersion == null || !Objects.equals(pendienteTokenVersion, usuario.getTokenVersion())) {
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
     * Comprueba en primer término si la identidad de Google ya está vinculada para que la reutilización de un pendiente
     * responda {@link ErrorCodigo#IDENTIDAD_YA_VINCULADA} en lugar de duplicidad de correo.
     * @param nombre nombre proporcionado por Google
     * @param correo correo verificado provisto por Google
     * @param telefono teléfono validado ingresado por el cliente
     * @param sub identificador inmutable de Google
     * @return usuario registrado
     * @throws NegocioException si la identidad de Google ya se encuentra vinculada o el correo ya está registrado
     */
    @Transactional
    public Usuario registrarCliente(String nombre, String correo, String telefono, String sub) {
        limitador.comprobarCorreo(correo);
        String correoNorm = correo.toLowerCase(Locale.ROOT);
        if (identidades.findByProveedorAndSujeto("GOOGLE", sub).isPresent()) {
            throw new NegocioException(ErrorCodigo.IDENTIDAD_YA_VINCULADA, "Esta identidad de Google ya está vinculada.");
        }
        if (usuarios.findByCorreo(correoNorm).isPresent()) {
            throw new NegocioException(ErrorCodigo.CORREO_DUPLICADO, "El correo ya está registrado.");
        }
        var ahora = clock.instant();
        Usuario usuario = usuarios.saveAndFlush(Usuario.crearClienteSinPassword(nombre, correoNorm, telefono, ahora, ahora));
        clientes.saveAndFlush(new Cliente(usuario, ahora));
        identidades.saveAndFlush(new IdentidadExterna(usuario, "GOOGLE", sub, correoNorm, ahora));
        LOG.info("Registro de cliente con Google exitoso para usuario id={}.", usuario.getId());
        return usuario;
    }

    /**
     * Procesa de forma transaccional el retorno de Google OAuth2 clasificando y ejecutando
     * los casos A, B, C o D según V2-DA-128.
     * Actualiza {@code ultimo_uso_en} de la identidad federada en caso A.
     * Exige {@code email_verified=true} para casos B, C y D; si no, devuelve error.
     * Si la cuenta del mismo correo en caso C es {@code ADMIN_PLATAFORMA}, devuelve error.
     *
     * @param sub identificador inmutable de Google
     * @param email correo provisto por Google
     * @param emailVerified indicador de verificación de correo por Google
     * @param name nombre público del perfil de Google
     * @param proposito propósito de la petición ("ENTRAR" o "VINCULAR")
     * @param usuarioId identificador de la cuenta en sesión (solo si propósito es "VINCULAR")
     * @param tokenVersion versión del token de sesión (solo si propósito es "VINCULAR")
     * @return resultado inmutable con la acción a seguir (ok, completar, vincular, confirmar-vinculo o error)
     */
    @Transactional
    public ResultadoCallbackGoogle procesarCallback(String sub, String email, boolean emailVerified,
            String name, String proposito, Long usuarioId, Integer tokenVersion) {
        if (email == null || email.isBlank()) {
            LOG.warn("Retorno de Google sin correo electrónico.");
            return ResultadoCallbackGoogle.error();
        }

        // Caso D: propósito VINCULAR con sesión activa (exige email_verified=true)
        if ("VINCULAR".equals(proposito)) {
            if (!emailVerified) {
                LOG.warn("Vinculación en sesión rechazada: correo de Google no verificado.");
                return ResultadoCallbackGoogle.error();
            }
            long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
            PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                    "VINCULAR_SESION", sub, email.toLowerCase(Locale.ROOT),
                    name != null ? name : "", usuarioId, tokenVersion, exp);
            LOG.info("Flujo Google D iniciado para usuario id={}.", usuarioId);
            return ResultadoCallbackGoogle.confirmarVinculo(pendiente);
        }

        // Casos A, B y C
        Optional<IdentidadExterna> optIdentidad = identidades.findByProveedorAndSujeto("GOOGLE", sub);

        // Caso A: sub vinculado a una cuenta activa
        if (optIdentidad.isPresent()) {
            IdentidadExterna identidad = optIdentidad.get();
            Usuario usuario = identidad.getUsuario();
            if (!usuario.isActivo() || usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
                LOG.warn("Acceso Google fallido para usuario id={}: inactivo o ADMIN_PLATAFORMA.", usuario.getId());
                return ResultadoCallbackGoogle.error();
            }
            identidad.registrarUso(clock.instant());
            identidades.save(identidad);
            LOG.info("Acceso Google exitoso para usuario id={}.", usuario.getId());
            return ResultadoCallbackGoogle.ok(usuario);
        }

        String correoNorm = email.toLowerCase(Locale.ROOT);
        Optional<Usuario> optUsuario = usuarios.findByCorreo(correoNorm);

        // Caso C: sub nuevo con cuenta existente con el mismo correo
        if (optUsuario.isPresent()) {
            Usuario usuario = optUsuario.get();
            if (!usuario.isActivo() || usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
                LOG.warn("Acceso Google rechazado: cuenta inactiva o ADMIN_PLATAFORMA.");
                return ResultadoCallbackGoogle.error();
            }
            if (!emailVerified) {
                LOG.warn("Acceso Google rechazado: correo no verificado.");
                return ResultadoCallbackGoogle.error();
            }
            long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
            PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                    "VINCULAR_CONTRASENA", sub, correoNorm, name != null ? name : "",
                    null, null, exp);
            LOG.info("Flujo Google C iniciado para cuenta existente.");
            return ResultadoCallbackGoogle.vincular(pendiente);
        }

        // Caso B: sub nuevo y ninguna cuenta con ese correo
        if (!emailVerified) {
            LOG.warn("Acceso Google rechazado: correo no verificado.");
            return ResultadoCallbackGoogle.error();
        }
        long exp = clock.instant().plus(Duration.ofMinutes(10)).getEpochSecond();
        PendienteGoogleEstado pendiente = new PendienteGoogleEstado(
                "REGISTRO", sub, correoNorm, name != null ? name : "",
                null, null, exp);
        LOG.info("Flujo Google B iniciado para registro nuevo.");
        return ResultadoCallbackGoogle.completar(pendiente);
    }

    /**
     * Valida la cuenta activa del actor autenticado para iniciar el flujo de vinculación (Caso D).
     * @param actorId identificador de la cuenta en sesión
     * @return usuario persistido validado
     * @throws NegocioException si la cuenta no existe o está inactiva (NO_AUTENTICADO) o es ADMIN_PLATAFORMA (PROHIBIDO)
     */
    @Transactional(readOnly = true)
    public Usuario validarInicioVinculacion(long actorId) {
        Usuario usuario = usuarios.findById(actorId).filter(Usuario::isActivo)
                .orElseThrow(() -> new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida."));
        if (usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO,
                    "El administrador de plataforma no puede vincular con Google.");
        }
        return usuario;
    }
}
