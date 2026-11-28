package pe.barberturno.auth.google.dto;

import java.util.Map;
import java.util.Set;

/**
 * Representación serializable en JSON del estado de la petición OAuth2 en cookie BT_OAUTH (V2-DA-126).
 * Sustituye la serialización nativa de Java por JSON firmado con HMAC-SHA256.
 * @param authorizationUri URI de autorización del proveedor
 * @param clientId identificador de cliente registrado
 * @param redirectUri URI de redirección hacia el callback
 * @param scopes conjunto de alcances solicitados
 * @param state valor aleatorio CSRF de OAuth2
 * @param additionalParameters parámetros adicionales como PKCE challenge y nonce
 * @param attributes atributos de la petición, incluyendo PKCE code_verifier y returnUrl
 * @param exp instante epoch second de expiración (5 min)
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
public record SolicitudOAuthEstado(
        String authorizationUri,
        String clientId,
        String redirectUri,
        Set<String> scopes,
        String state,
        Map<String, Object> additionalParameters,
        Map<String, Object> attributes,
        long exp
) {
}
