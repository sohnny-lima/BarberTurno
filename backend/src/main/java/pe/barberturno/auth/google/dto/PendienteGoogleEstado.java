package pe.barberturno.auth.google.dto;

/**
 * Estado firmado en cookie BT_GOOGLE_PENDIENTE para completar registro o vincular (V2-DA-128).
 * Cookie HttpOnly, SameSite=Lax, de 10 min y de un solo uso.
 * @param tipo estado del flujo (REGISTRO, VINCULAR_CONTRASENA o VINCULAR_SESION)
 * @param sub identificador inmutable provisto por Google (sujeto)
 * @param correo correo verificado provisto por Google
 * @param nombre nombre informado por Google
 * @param usuarioId identificador de usuario en sesión (solo en Caso D)
 * @param tokenVersion versión de sesión vigente (solo en Caso D)
 * @param exp instante epoch second de expiración
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record PendienteGoogleEstado(
        String tipo,
        String sub,
        String correo,
        String nombre,
        Long usuarioId,
        Integer tokenVersion,
        long exp
) {
}
