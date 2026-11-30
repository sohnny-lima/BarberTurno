package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.barberturno.auth.AuthService;
import pe.barberturno.auth.EmisorSesion;
import pe.barberturno.auth.dto.UsuarioSesionDto;
import pe.barberturno.auth.google.dto.PendienteGoogleDto;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.auth.google.dto.ProveedoresDto;
import pe.barberturno.auth.google.dto.VinculacionInicioDto;
import pe.barberturno.auth.google.dto.VincularGoogleDto;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.platform.RolPlataforma;
import pe.barberturno.users.Usuario;
import pe.barberturno.users.UsuarioRepository;

/**
 * Endpoints globales para el flujo de autenticación y vinculación con Google (V2-DA-128).
 * Expone disponibilidad de proveedores, preparación de vinculación, consulta de pendientes
 * y confirmaciones de vinculación con contraseña o sesión activa.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@RestController
@RequestMapping("/api/auth")
public class GoogleAuthController {

    private final GoogleAuthService googleAuthService;
    private final AuthService authService;
    private final UsuarioRepository usuarios;
    private final CookiesGoogle cookies;
    private final EmisorSesion emisorSesion;
    private final boolean googleHabilitado;
    private final boolean recuperacionCorreo;

    /**
     * Construye el controlador inyectando servicios de autenticación y repositorio de usuarios.
     * @param googleAuthService servicio de lógica de negocio para Google
     * @param authService servicio de autenticación principal
     * @param usuarios repositorio de usuarios
     * @param cookies gestor de cookies firmadas
     * @param emisorSesion emisor compartido de cookies de sesión
     * @param googleHabilitado indicador de activación del proveedor Google
     * @param envioCorreo envío de correo configurado; decide si se ofrece la recuperación por correo
     */
    public GoogleAuthController(GoogleAuthService googleAuthService, AuthService authService,
            UsuarioRepository usuarios, CookiesGoogle cookies, EmisorSesion emisorSesion,
            @Value("${barberturno.google.habilitado:false}") boolean googleHabilitado,
            pe.barberturno.auth.recuperacion.EnvioCorreo envioCorreo) {
        this.recuperacionCorreo = envioCorreo.disponible();
        this.googleAuthService = Objects.requireNonNull(googleAuthService, "googleAuthService");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.usuarios = Objects.requireNonNull(usuarios, "usuarios");
        this.cookies = Objects.requireNonNull(cookies, "cookies");
        this.emisorSesion = Objects.requireNonNull(emisorSesion, "emisorSesion");
        this.googleHabilitado = googleHabilitado;
    }

    /**
     * Consulta pública de proveedores externos habilitados en el servidor.
     * @return DTO indicando si Google está disponible
     */
    @GetMapping("/proveedores")
    public ProveedoresDto proveedores() {
        return new ProveedoresDto(googleHabilitado, recuperacionCorreo);
    }

    /**
     * Prepara el inicio del flujo de vinculación desde el perfil para una sesión activa.
     * Emite la cookie efímera BT_GOOGLE_INICIO y devuelve la URL relativa de inicio de OAuth2.
     * @param actor usuario actualmente autenticado
     * @param response salida servlet que recibe la cookie firmada
     * @return DTO con la URL de autorización relativa
     * @throws NegocioException si Google está deshabilitado (404), la sesión es inválida o el usuario es ADMIN_PLATAFORMA (403)
     */
    @PostMapping("/google/vinculacion")
    public ResponseEntity<VinculacionInicioDto> iniciarVinculacion(
            @AuthenticationPrincipal UsuarioAutenticado actor,
            HttpServletResponse response) {
        if (!googleHabilitado) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "Google no está habilitado.");
        }
        if (actor == null) {
            throw new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida.");
        }
        if (actor.rolPlataforma() == RolPlataforma.ADMIN_PLATAFORMA) {
            throw new NegocioException(ErrorCodigo.PROHIBIDO,
                    "El administrador de plataforma no puede vincular con Google.");
        }
        Usuario usuario = googleAuthService.validarInicioVinculacion(actor.id());
        cookies.emitirInicioVinculacion(usuario.getId(), usuario.getTokenVersion(), response);
        return ResponseEntity.ok(new VinculacionInicioDto("/oauth2/authorization/google?returnUrl=/perfil"));
    }

    /**
     * Consulta pública de la operación federada pendiente almacenada en cookie firmada.
     * Permite a la SPA presentar el formulario correspondiente sin consumir la cookie.
     * @param request solicitud servlet que porta BT_GOOGLE_PENDIENTE
     * @return DTO con tipo, correo y nombre
     * @throws NegocioException si Google está deshabilitado (404), la cookie no existe, expiró o está manipulada (404 NO_ENCONTRADO)
     */
    @GetMapping("/google/pendiente")
    public PendienteGoogleDto pendiente(HttpServletRequest request) {
        if (!googleHabilitado) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "Google no está habilitado.");
        }
        PendienteGoogleEstado estado = cookies.leerPendiente(request);
        if (estado == null) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No hay una operación pendiente de Google.");
        }
        return new PendienteGoogleDto(estado.tipo(), estado.correo(), estado.nombre());
    }

    /**
     * Vincula una cuenta existente con el correo verificado de Google previa comprobación de contraseña (Caso C).
     * El pendiente solo se consume si la vinculación termina exitosamente. Con contraseña errónea se conserva
     * la cookie y continúa aplicando el límite de reintentos RN-25.
     * Consigue sesión y renueva el token CSRF.
     * @param datos contraseña ingresada por el usuario
     * @param request solicitud servlet con la cookie pendiente
     * @param response salida servlet que recibe BT_SESION y XSRF-TOKEN
     * @return datos de sesión de la cuenta vinculada
     * @throws NegocioException si Google está deshabilitado (404), no hay pendiente VINCULAR_CONTRASENA o fallan las credenciales
     */
    @PostMapping("/google/vincular")
    public ResponseEntity<UsuarioSesionDto> vincular(
            @Valid @RequestBody VincularGoogleDto datos,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (!googleHabilitado) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "Google no está habilitado.");
        }
        PendienteGoogleEstado estado = cookies.leerPendiente(request);
        if (estado == null || !"VINCULAR_CONTRASENA".equals(estado.tipo())) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No hay una vinculación pendiente de Google.");
        }
        Usuario usuario = googleAuthService.vincularConPassword(estado.correo(), datos.password(), estado.sub());
        cookies.borrarPendiente(response);
        emisorSesion.emitirSesion(usuario, request, response);
        return ResponseEntity.ok(authService.sesion(usuario));
    }

    /**
     * Confirma la vinculación de Google para una sesión activa iniciada con propósito VINCULAR (Caso D).
     * Exige correspondencia exacta de usuarioId y tokenVersion.
     * @param actor usuario actualmente autenticado
     * @param request solicitud servlet con la cookie pendiente
     * @param response salida servlet que recibe BT_SESION y XSRF-TOKEN
     * @return datos de sesión de la cuenta vinculada
     * @throws NegocioException si Google está deshabilitado (404), no hay pendiente VINCULAR_SESION o si la sesión cambió (409 CONFLICTO)
     */
    @PostMapping("/google/vincular/confirmar")
    public ResponseEntity<UsuarioSesionDto> confirmarVinculacion(
            @AuthenticationPrincipal UsuarioAutenticado actor,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (!googleHabilitado) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "Google no está habilitado.");
        }
        if (actor == null) {
            throw new NegocioException(ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida.");
        }
        PendienteGoogleEstado estado = cookies.consumirPendiente(request, response);
        if (estado == null || !"VINCULAR_SESION".equals(estado.tipo())) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No hay una confirmación de vinculación pendiente.");
        }
        Usuario usuario = googleAuthService.confirmarVinculacion(actor.id(), estado.sub(), estado.correo(),
                estado.usuarioId(), estado.tokenVersion());
        emisorSesion.emitirSesion(usuario, request, response);
        return ResponseEntity.ok(authService.sesion(usuario));
    }
}
