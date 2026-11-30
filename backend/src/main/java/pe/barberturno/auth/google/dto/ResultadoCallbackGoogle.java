package pe.barberturno.auth.google.dto;

import java.util.Objects;
import pe.barberturno.users.Usuario;

/**
 * Resultado inmutable del procesamiento del callback de Google OAuth2 (V2-DA-128).
 * Contiene el resultado ("ok", "completar", "vincular", "confirmar-vinculo", "error"),
 * la entidad de usuario autenticada si la sesión debe emitirse (caso A) y el estado
 * pendiente si debe emitirse la cookie firmada BT_GOOGLE_PENDIENTE (casos B, C o D).
 *
 * @param resultado estado de la redirección SPA ("ok", "completar", "vincular", "confirmar-vinculo", "error")
 * @param usuario cuenta de usuario autenticada para emisión de BT_SESION (solo caso A)
 * @param pendiente estado firmado para emisión de BT_GOOGLE_PENDIENTE (casos B, C y D)
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record ResultadoCallbackGoogle(
        String resultado,
        Usuario usuario,
        PendienteGoogleEstado pendiente) {

    /**
     * Construye el resultado validando que el indicador no sea nulo.
     * @param resultado estado de la redirección
     * @param usuario cuenta autenticada
     * @param pendiente estado pendiente
     */
    public ResultadoCallbackGoogle {
        Objects.requireNonNull(resultado, "resultado");
    }

    /**
     * Crea un resultado de error genérico.
     * @return resultado con resultado="error" y sin usuario ni pendiente
     */
    public static ResultadoCallbackGoogle error() {
        return new ResultadoCallbackGoogle("error", null, null);
    }

    /**
     * Crea un resultado exitoso para caso A con inicio de sesión inmediato.
     * @param usuario cuenta autenticada
     * @return resultado con resultado="ok" y usuario asociado
     */
    public static ResultadoCallbackGoogle ok(Usuario usuario) {
        return new ResultadoCallbackGoogle("ok", Objects.requireNonNull(usuario, "usuario"), null);
    }

    /**
     * Crea un resultado que requiere completar registro (caso B).
     * @param pendiente estado firmado de registro
     * @return resultado con resultado="completar" y pendiente asociado
     */
    public static ResultadoCallbackGoogle completar(PendienteGoogleEstado pendiente) {
        return new ResultadoCallbackGoogle("completar", null, Objects.requireNonNull(pendiente, "pendiente"));
    }

    /**
     * Crea un resultado que requiere vincular con contraseña (caso C).
     * @param pendiente estado firmado de vinculación con contraseña
     * @return resultado con resultado="vincular" y pendiente asociado
     */
    public static ResultadoCallbackGoogle vincular(PendienteGoogleEstado pendiente) {
        return new ResultadoCallbackGoogle("vincular", null, Objects.requireNonNull(pendiente, "pendiente"));
    }

    /**
     * Crea un resultado que requiere confirmar vinculación de sesión (caso D).
     * @param pendiente estado firmado de vinculación en sesión
     * @return resultado con resultado="confirmar-vinculo" y pendiente asociado
     */
    public static ResultadoCallbackGoogle confirmarVinculo(PendienteGoogleEstado pendiente) {
        return new ResultadoCallbackGoogle("confirmar-vinculo", null, Objects.requireNonNull(pendiente, "pendiente"));
    }
}
