package pe.barberturno.billing;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import pe.barberturno.auth.EmisorSesion;
import pe.barberturno.billing.dto.*;
import pe.barberturno.common.security.UsuarioAutenticado;

/**
 * API de alta pública del dueño y alta adicional desde una cuenta autenticada.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@RestController
public class RegistroNegocioController {
    private final RegistroNegocioService registros;
    private final EmisorSesion sesiones;

    /**
     * Recibe el servicio atómico de alta y el emisor común de cookies de sesión.
     * @param registros transacción de cuenta, negocio, pertenencia y prueba
     * @param sesiones emisor de BT_SESION y XSRF-TOKEN
     */
    public RegistroNegocioController(RegistroNegocioService registros, EmisorSesion sesiones) {
        this.registros = registros;
        this.sesiones = sesiones;
    }

    /**
     * Registra negocio y propietario, y entrega sesión iniciada con estado 201.
     * @param datos identidad, negocio y aceptación validados
     * @param peticion solicitud que superó la protección CSRF
     * @param respuesta salida que recibe las cookies nuevas
     * @return metadatos de negocio y vencimiento de prueba
     */
    @PostMapping("/api/registro-negocio")
    public ResponseEntity<NegocioRegistradoDto> registrar(@Valid @RequestBody RegistroNegocioDto datos,
            HttpServletRequest peticion, HttpServletResponse respuesta) {
        var alta = registros.registrar(datos);
        sesiones.emitirSesion(alta.usuario(), peticion, respuesta);
        return ResponseEntity.status(201).body(alta.negocio());
    }

    /**
     * Crea otro negocio bajo la cuenta autenticada, sin crear una identidad nueva.
     * @param datos nombre y slug nuevos validados
     * @param actor principal global revalidado
     * @return metadatos del nuevo negocio
     */
    @PostMapping("/api/mis-negocios")
    public ResponseEntity<NegocioRegistradoDto> crear(@Valid @RequestBody NuevoNegocioDto datos,
            @AuthenticationPrincipal UsuarioAutenticado actor) {
        return ResponseEntity.status(201).body(registros.crear(datos, actor));
    }
}
