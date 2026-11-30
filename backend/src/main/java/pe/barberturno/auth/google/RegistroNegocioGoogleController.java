package pe.barberturno.auth.google;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import pe.barberturno.auth.AuthService;
import pe.barberturno.auth.EmisorSesion;
import pe.barberturno.auth.dto.UsuarioSesionDto;
import pe.barberturno.auth.google.dto.PendienteGoogleEstado;
import pe.barberturno.auth.google.dto.RegistroGoogleDto;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.users.Usuario;

/**
 * Registro público de cuenta y ficha de cliente mediante Google en el negocio de la ruta canónica (Caso B, V2-DA-128).
 * Crea en una sola transacción atómica la cuenta sin contraseña, la ficha local y la identidad externa.
 * Responde 404 NO_ENCONTRADO sin consumir cookies si Google no está habilitado.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.1
 */
@RestController
public class RegistroNegocioGoogleController {

    private final GoogleAuthService googleAuthService;
    private final AuthService authService;
    private final CookiesGoogle cookies;
    private final EmisorSesion emisorSesion;
    private final boolean googleHabilitado;

    /**
     * Construye el controlador inyectando los servicios de registro, emisión de sesión y bandera de habilitación.
     * @param googleAuthService servicio transaccional de Google
     * @param authService servicio de autenticación para proyectar sesión
     * @param cookies gestor de cookies firmadas
     * @param emisorSesion emisor compartido de cookies de sesión
     * @param googleHabilitado indicador de activación del proveedor Google
     */
    @Autowired
    public RegistroNegocioGoogleController(GoogleAuthService googleAuthService,
            AuthService authService, CookiesGoogle cookies, EmisorSesion emisorSesion,
            @Value("${barberturno.google.habilitado:false}") boolean googleHabilitado) {
        this.googleAuthService = Objects.requireNonNull(googleAuthService, "googleAuthService");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.cookies = Objects.requireNonNull(cookies, "cookies");
        this.emisorSesion = Objects.requireNonNull(emisorSesion, "emisorSesion");
        this.googleHabilitado = googleHabilitado;
    }

    /**
     * Constructor de compatibilidad que mantiene la firma pública previa para pruebas unitarias.
     * @param googleAuthService servicio transaccional de Google
     * @param authService servicio de autenticación para proyectar sesión
     * @param cookies gestor de cookies firmadas
     * @param emisorSesion emisor compartido de cookies de sesión
     */
    public RegistroNegocioGoogleController(GoogleAuthService googleAuthService,
            AuthService authService, CookiesGoogle cookies, EmisorSesion emisorSesion) {
        this(googleAuthService, authService, cookies, emisorSesion, true);
    }

    /**
     * Completa el registro de cliente con Google asociándolo al negocio resuelto por la ruta canónica.
     * Si Google está deshabilitado, responde 404 NO_ENCONTRADO sin leer ni consumir cookies.
     * @param datos teléfono y aceptación de privacidad ingresados por el usuario
     * @param request solicitud servlet que contiene la cookie BT_GOOGLE_PENDIENTE
     * @param response salida servlet que recibe BT_SESION y XSRF-TOKEN
     * @return datos de sesión del nuevo cliente con estado HTTP 201
     * @throws NegocioException si Google está deshabilitado, no hay pendiente REGISTRO o el teléfono o privacidad son inválidos
     */
    @PostMapping("/api/registro/google")
    public ResponseEntity<UsuarioSesionDto> registrarGoogle(
            @Valid @RequestBody RegistroGoogleDto datos,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (!googleHabilitado) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "Google no está habilitado.");
        }
        PendienteGoogleEstado estado = cookies.consumirPendiente(request, response);
        if (estado == null || !"REGISTRO".equals(estado.tipo())) {
            throw new NegocioException(ErrorCodigo.NO_ENCONTRADO, "No hay un registro pendiente de Google.");
        }
        Usuario usuario = googleAuthService.registrarCliente(estado.nombre(), estado.correo(),
                datos.telefono(), estado.sub());
        emisorSesion.emitirSesion(usuario, request, response);
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.sesion(usuario));
    }
}
