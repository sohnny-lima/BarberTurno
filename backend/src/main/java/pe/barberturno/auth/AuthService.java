package pe.barberturno.auth;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.auth.dto.*;
import pe.barberturno.common.error.*;
import pe.barberturno.common.error.ManejadorErrores.ErrorCampo;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.scheduling.BarberoRepository;
import pe.barberturno.users.*;
import pe.barberturno.platform.*;
import pe.barberturno.common.tenancy.ProveedorNegocioActual;
import pe.barberturno.customers.ClienteRepository;

/**
 * Gestiona RF-01, RF-02 y RF-15 con BCrypt, bloqueo temporal RN-25 y revocación por token_version.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Service
public class AuthService {
    private static final Logger LOG = LoggerFactory.getLogger(AuthService.class);
    private static final String CREDENCIALES = "No se pudo iniciar sesión con las credenciales indicadas.";
    private final pe.barberturno.common.security.LimitadorRegistro limitador;
    private final UsuarioRepository usuarios;
    private final BarberoRepository barberos;
    private final PasswordEncoder passwords;
    private final Clock clock;
    private final MembresiaRepository membresias;
    private final ProveedorNegocioActual negocio;
    private final ClienteRepository clientes;
    private final PoliticaPassword politica = new PoliticaPassword();
    private final String hashFicticio;

    /**
     * Inyecta persistencia, BCrypt y reloj; prepara un hash ficticio para verificar también cuentas
     * inexistentes.
     * @param usuarios identidades persistidas
     * @param barberos perfiles opcionales
     * @param passwords BCrypt de coste 12
     * @param clock reloj de negocio
     * @param membresias pertenencias explícitas sin CRUD global
     * @param negocio ámbito resuelto por la ruta o por un ejecutor explícito
     * @param clientes fichas locales para calcular el papel de cliente en cada petición
     * @param limitador límite de intentos de registro por correo y por cuenta (V2-DA-155)
     */
    public AuthService(UsuarioRepository usuarios, BarberoRepository barberos,
            PasswordEncoder passwords, Clock clock, MembresiaRepository membresias, ProveedorNegocioActual negocio,
            ClienteRepository clientes, pe.barberturno.common.security.LimitadorRegistro limitador) {
        this.limitador = limitador;
        this.usuarios = usuarios;
        this.barberos = barberos;
        this.passwords = passwords;
        this.clock = clock;
        this.membresias = membresias;
        this.negocio = negocio;
        this.clientes = clientes;
        hashFicticio = passwords.encode(UUID.randomUUID().toString());
    }

    /**
     * Crea cuenta y ficha local activas en una sola transacción, con consentimiento y BCrypt.
     * Un correo existente se rechaza sin vincular su cuenta ni crear ficha (V2-03).
     * @param datos registro validado
     * @return usuario recién creado
     * @throws NegocioException si el correo existe (CORREO_DUPLICADO) o la contraseña incumple RN-25
     * (VALIDACION)
     */
    @Transactional
    public Usuario registrar(RegistroDto datos) {
        limitador.comprobarCorreo(datos.correo());
        validarPassword(datos.password());
        String correo = normalizar(datos.correo());
        if (usuarios.findByCorreo(correo).isPresent()) {
            throw new NegocioException(ErrorCodigo.CORREO_DUPLICADO, "El correo ya está registrado.");
        }
        var ahora = clock.instant();
        Usuario usuario = usuarios.saveAndFlush(new Usuario(datos.nombre(), correo, datos.telefono(),
                passwords.encode(datos.password()), Rol.CLIENTE, ahora, ahora));
        clientes.saveAndFlush(new pe.barberturno.customers.Cliente(usuario, ahora));
        LOG.info("Registro de usuario id={}.", usuario.getId());
        return usuario;
    }

    /**
     * Serializa el acceso con PESSIMISTIC_WRITE sobre usuario; conserva los fallos aun al rechazar la
     * transacción. RN-25 bloquea cinco fallos durante quince minutos y reinicia el contador al acertar o vencer
     * el bloqueo.
     * @param datos credenciales
     * @return usuario autenticado
     * @throws NegocioException si la cuenta no existe, está inactiva o la clave es incorrecta
     * (CREDENCIALES_INVALIDAS), o el bloqueo RN-25 está vigente o se alcanza el quinto fallo
     * (CUENTA_BLOQUEADA_TEMPORALMENTE)
     */
    @Transactional(noRollbackFor = NegocioException.class)
    public Usuario login(LoginDto datos) {
        return verificarCredenciales(datos.correo(), datos.password());
    }

    /**
     * Autentica una cuenta por correo y contraseña aplicando la política de bloqueo temporal RN-25.
     * Si la cuenta no posee contraseña local (hash nulo), compara contra un hash ficticio para mitigar
     * ataques de temporización y aplica el mismo rechazo e incremento de intentos fallidos.
     * @param correo correo de acceso a verificar
     * @param password credencial en texto plano
     * @return usuario autenticado y con contador de fallos reiniciado
     * @throws NegocioException si las credenciales son inválidas o la cuenta está bloqueada temporalmente
     */
    @Transactional(noRollbackFor = NegocioException.class)
    public Usuario verificarCredenciales(String correo, String password) {
        var encontrado = usuarios.bloquearPorCorreo(normalizar(correo));
        if (encontrado.isEmpty()) {
            coincide(password, hashFicticio);
            LOG.info("Login fallido de cuenta no encontrada.");
            throw rechazo(ErrorCodigo.CREDENCIALES_INVALIDAS);
        }
        Usuario usuario = encontrado.get();
        var ahora = clock.instant();
        boolean tieneHash = usuario.getPasswordHash() != null;
        boolean correcta = tieneHash && coincide(password, usuario.getPasswordHash());
        if (!tieneHash) {
            coincide(password, hashFicticio);
        }
        if (!usuario.isActivo()) {
            LOG.info("Login fallido de usuario id={}.", usuario.getId());
            throw rechazo(ErrorCodigo.CREDENCIALES_INVALIDAS);
        }
        if (usuario.getBloqueadoHasta() != null && ahora.isBefore(usuario.getBloqueadoHasta())) {
            throw rechazo(ErrorCodigo.CUENTA_BLOQUEADA_TEMPORALMENTE);
        }
        // Un bloqueo vencido inicia una nueva serie de intentos.
        if (usuario.getBloqueadoHasta() != null) usuario.registrarAccesoCorrecto(ahora);
        if (!correcta) {
            boolean bloquear = usuario.getIntentosFallidos() + 1 >= 5;
            usuario.registrarIntentoFallido(bloquear ? ahora.plus(Duration.ofMinutes(15)) : null, ahora);
            LOG.info("Login fallido de usuario id={}.", usuario.getId());
            if (bloquear) LOG.warn("Bloqueo temporal de usuario id={}.", usuario.getId());
            throw rechazo(bloquear ? ErrorCodigo.CUENTA_BLOQUEADA_TEMPORALMENTE
                    : ErrorCodigo.CREDENCIALES_INVALIDAS);
        }
        usuario.registrarAccesoCorrecto(ahora);
        return usuario;
    }

    /**
     * Proyecta identidad, perfil opcional y roles de presentación revalidados (V2-DA-45).
     * Los roles describen esta sesión; no sustituyen la autorización en cada operación.
     * @param usuario identidad persistida
     * @return DTO sin datos sensibles
     */
    @Transactional(readOnly = true)
    public UsuarioSesionDto sesion(Usuario usuario) {
        var principal = principal(usuario);
        return new UsuarioSesionDto(usuario.getId(), usuario.getNombre(), usuario.getCorreo(),
                principal.rol(), principal.barberoId().orElse(null),
                usuario.isDebeCambiarPassword(), usuario.getRolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA
                        ? RolPlataforma.ADMIN_PLATAFORMA : null,
                principal.rolNegocio().orElse(null));
    }

    /**
     * Proyecta identidad vigente y perfil de barbero opcional sin datos sensibles para RF-02.
     * @param id id validado por el resource server
     * @return datos públicos vigentes
     * @throws NegocioException si la identidad solicitada por id ya no existe (NO_AUTENTICADO)
     */
    @Transactional(readOnly = true)
    public UsuarioSesionDto sesion(long id) {
        return sesion(usuarios.findById(id).orElseThrow(() -> rechazo(ErrorCodigo.NO_AUTENTICADO)));
    }

    /**
     * Revalida cuenta, token_version, membresía y ficha activa; usuario.rol y el JWT no conceden roles.
     * X-BT-Papel: CLIENTE, validada en una ruta /api/n/{slug}/… por el resolutor, omite membresía
     * y perfil profesional. Solo una ficha activa concede CLIENTE; sin ella el rol queda vacío.
     * @param id identificador del token
     * @param tokenVersion versión firmada
     * @return principal vigente o vacío ante una revocación
     */
    @Transactional(readOnly = true)
    public java.util.Optional<UsuarioAutenticado> autenticar(long id, int tokenVersion) {
        return usuarios.findById(id).filter(u -> u.isActivo() && u.getTokenVersion() == tokenVersion)
                .map(this::principal);
    }

    private UsuarioAutenticado principal(Usuario usuario) {
        var ambito = negocio.negocioActual();
        var rolNegocio = ambito.isPresent() && !negocio.clienteSolicitado()
                ? membresias.findByNegocioIdAndUsuarioId(ambito.getAsLong(), usuario.getId())
                        .filter(Membresia::isActiva).map(Membresia::getRol)
                : java.util.Optional.<RolNegocio>empty();
        Rol efectivo = rolNegocio.map(RolNegocio::rolEfectivo)
                .orElseGet(() -> ambito.isPresent() && clientes.existsByUsuarioIdAndActivoTrue(usuario.getId()) ? Rol.CLIENTE : null);
        var perfil = rolNegocio.isPresent() ? barberos.buscarIdPorUsuario(usuario.getId()) : java.util.Optional.<Long>empty();
        return new UsuarioAutenticado(usuario.getId(), efectivo, perfil,
                usuario.isDebeCambiarPassword(), usuario.getRolPlataforma(), rolNegocio);
    }

    /**
     * Crea o completa la cuenta configurada con administración global y, si hay ámbito, su propiedad.
     * No habilita cuentas inactivas ni cambia sus credenciales al completar permisos (RN-26).
     * Sin ámbito no crea membresías. Con negocio crea la membresía si falta, conserva toda revocación
     * y emite un aviso sin datos personales.
     * @param correo correo inicial configurado; vacío indica configuración incompleta
     * @param password contraseña inicial configurada; vacía omite la cuenta, nunca se registra
     * @param nombre nombre inicial configurado; vacío omite la cuenta
     * @throws NegocioException si hay que crear la cuenta y la contraseña configurada incumple RN-25 (VALIDACION)
     */
    @Transactional
    public void crearAdminInicial(String correo, String password, String nombre) {
        if (correo.isBlank() || password.isBlank() || nombre.isBlank()) {
            LOG.info("Administrador inicial sin configurar; no se crea ninguna cuenta.");
            return;
        }
        var ahora = clock.instant();
        Usuario admin = usuarios.findByCorreo(normalizar(correo)).orElseGet(() -> {
            validarPassword(password);
            return usuarios.saveAndFlush(new Usuario(nombre, normalizar(correo), null,
                    passwords.encode(password), Rol.ADMIN, null, ahora));
        });
        admin.habilitarAdministracionPlataforma();
        if (negocio.negocioActual().isEmpty()) {
            LOG.info("Registro de administrador inicial de plataforma id={}.", admin.getId());
            return;
        }
        long negocioId = negocio.negocioActual().orElseThrow();
        var propiedad = membresias.findByNegocioIdAndUsuarioId(negocioId, admin.getId())
                .orElseGet(() -> new Membresia(negocioId, admin.getId(), RolNegocio.PROPIETARIO, ahora));
        propiedad.acreditarPropietarioInicial(ahora);
        if (!propiedad.isActiva()) {
            LOG.warn("La membresía inicial está revocada; el arranque conserva la baja y no concede acceso.");
        }
        membresias.save(propiedad);
        LOG.info("Registro de administrador inicial id={}.", admin.getId());
    }

    /**
     * Bloquea usuario con PESSIMISTIC_WRITE, verifica credencial actual y RN-25; cambia el hash e incrementa
     * token_version revocando las sesiones anteriores.
     * @param id identidad autenticada
     * @param datos credencial actual y nueva propuesta
     * @return usuario con hash y versión nuevos para renovar la cookie
     * @throws NegocioException si no existe usuario activo (NO_AUTENTICADO), falla la credencial actual o la
     * nueva incumple RN-25 o coincide con la anterior (VALIDACION)
     */
    @Transactional
    public Usuario cambiarPassword(long id, CambiarPasswordDto datos) {
        Usuario usuario = usuarios.bloquearPorId(id).filter(Usuario::isActivo)
                .orElseThrow(() -> new NegocioException(ErrorCodigo.NO_AUTENTICADO,
                        "Se requiere una sesión válida."));
        if (!coincide(datos.passwordActual(), usuario.getPasswordHash())) {
            throw new NegocioException("No se pudo cambiar la contraseña.",
                    List.of(new ErrorCampo("passwordActual", "No se pudo verificar la contraseña actual.")));
        }
        var errores = politica.validar(datos.passwordNueva()).stream()
                .map(incumplimiento -> new ErrorCampo("passwordNueva", switch (incumplimiento) {
                    case OBLIGATORIA -> "La contraseña nueva es obligatoria.";
                    case LONGITUD -> "Debe tener entre 8 y 72 caracteres.";
                    case BYTES_UTF8 -> "Debe ocupar como máximo 72 bytes UTF-8.";
                    case LETRA -> "Debe incluir al menos una letra.";
                    case DIGITO -> "Debe incluir al menos un dígito.";
                })).toList();
        if (!errores.isEmpty()) throw new NegocioException("Revise la contraseña nueva.", errores);
        if (coincide(datos.passwordNueva(), usuario.getPasswordHash())) {
            throw new NegocioException("Revise la contraseña nueva.",
                    List.of(new ErrorCampo("passwordNueva", "Debe ser distinta de la contraseña actual.")));
        }
        usuario.cambiarPassword(passwords.encode(datos.passwordNueva()), false, clock.instant());
        return usuario;
    }

    private boolean coincide(String password, String hash) {
        boolean longitudValida = password.getBytes(StandardCharsets.UTF_8).length <= 72;
        boolean coincide = passwords.matches(longitudValida ? password : "entrada-fuera-del-limite", hash);
        return longitudValida && coincide;
    }
    private void validarPassword(String password) {
        if (!politica.validar(password).isEmpty()) {
            throw new NegocioException(ErrorCodigo.VALIDACION,
                    "La contraseña debe tener de 8 a 72 caracteres, máximo 72 bytes UTF-8, una letra y un dígito.");
        }
    }
    private String normalizar(String correo) { return correo.toLowerCase(Locale.ROOT); }
    private NegocioException rechazo(ErrorCodigo codigo) {
        return new NegocioException(codigo, CREDENCIALES);
    }
}
