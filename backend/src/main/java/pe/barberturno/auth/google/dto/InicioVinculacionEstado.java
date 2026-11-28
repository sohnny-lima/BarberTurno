package pe.barberturno.auth.google.dto;

/**
 * Estado firmado en cookie efímera BT_GOOGLE_INICIO para iniciar vinculación desde sesión (V2-DA-128).
 * Permite comunicar el propósito VINCULAR al resolver de la petición de autorización OAuth2.
 * @param proposito propósito de la operación (siempre VINCULAR)
 * @param usuarioId identificador de la cuenta autenticada
 * @param tokenVersion versión vigente del token al momento de iniciar
 * @param exp instante epoch second de expiración (5 min)
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record InicioVinculacionEstado(
        String proposito,
        long usuarioId,
        int tokenVersion,
        long exp
) {
}
