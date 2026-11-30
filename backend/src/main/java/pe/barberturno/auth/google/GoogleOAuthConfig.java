package pe.barberturno.auth.google;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Configuración de cliente Google OAuth2 (V2-DA-126).
 * Se activa condicionalmente solo si {@code barberturno.google.habilitado} es {@code true} y provee
 * el {@link ClientRegistrationRepository} y su resolutor de peticiones de autorización.
 * Admite sobreescritura opcional de URIs del proveedor para pruebas con un proveedor OIDC falso.
 *
 * @author Sohnny Walter Lima Infanzón
 * @version 1.1
 */
@Configuration(proxyBeanMethods = false)
public class GoogleOAuthConfig {

    /**
     * Constructor predeterminado de la configuración.
     */
    public GoogleOAuthConfig() {
    }

    /**
     * Registra el cliente OAuth2 de Google con alcances openid, email y profile solo si está habilitado.
     * Si se definen URIs opcionales (emisor, autorización, token, JWK o userInfo), sustituyen los de
     * {@link CommonOAuth2Provider#GOOGLE} para pruebas de integración; en producción no se definen.
     *
     * @param clientId identificador de cliente OAuth de Google
     * @param clientSecret secreto de cliente OAuth de Google
     * @param issuerUri URI opcional del emisor OIDC para pruebas; en producción no se define
     * @param authorizationUri URI opcional del endpoint de autorización para pruebas; en producción no se define
     * @param tokenUri URI opcional del endpoint de tokens para pruebas; en producción no se define
     * @param jwkSetUri URI opcional del conjunto de certificados JWK para pruebas; en producción no se define
     * @param userInfoUri URI opcional del endpoint de información de usuario para pruebas; en producción no se define
     * @return repositorio en memoria con el registro de cliente configurado
     * @throws IllegalStateException si está habilitado pero faltan clientId o clientSecret
     */
    @Bean
    @ConditionalOnProperty(prefix = "barberturno.google", name = "habilitado", havingValue = "true")
    public ClientRegistrationRepository clientRegistrationRepository(
            @Value("${barberturno.google.client-id:}") String clientId,
            @Value("${barberturno.google.client-secret:}") String clientSecret,
            @Value("${barberturno.google.issuer-uri:}") String issuerUri,
            @Value("${barberturno.google.authorization-uri:}") String authorizationUri,
            @Value("${barberturno.google.token-uri:}") String tokenUri,
            @Value("${barberturno.google.jwk-set-uri:}") String jwkSetUri,
            @Value("${barberturno.google.user-info-uri:}") String userInfoUri) {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Google OAuth2 está habilitado pero faltan client-id o client-secret.");
        }
        ClientRegistration.Builder builder = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .scope("openid", "email", "profile");

        if (issuerUri != null && !issuerUri.isBlank()) {
            builder.issuerUri(issuerUri.trim());
        }
        if (authorizationUri != null && !authorizationUri.isBlank()) {
            builder.authorizationUri(authorizationUri.trim());
        }
        if (tokenUri != null && !tokenUri.isBlank()) {
            builder.tokenUri(tokenUri.trim());
        }
        if (jwkSetUri != null && !jwkSetUri.isBlank()) {
            builder.jwkSetUri(jwkSetUri.trim());
        }
        if (userInfoUri != null && !userInfoUri.isBlank()) {
            builder.userInfoUri(userInfoUri.trim());
        }

        return new InMemoryClientRegistrationRepository(builder.build());
    }

    /**
     * Construye el resolutor de autorización personalizado con PKCE cuando el cliente está activo.
     * @param clientRegistrationRepository repositorio de registros de cliente
     * @param cookies gestor de cookies de Google
     * @return resolutor con soporte para returnUrl y propósito
     */
    @Bean
    @ConditionalOnProperty(prefix = "barberturno.google", name = "habilitado", havingValue = "true")
    public GoogleOAuth2AuthorizationRequestResolver googleOAuth2AuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrationRepository,
            CookiesGoogle cookies) {
        return new GoogleOAuth2AuthorizationRequestResolver(clientRegistrationRepository, cookies);
    }
}
