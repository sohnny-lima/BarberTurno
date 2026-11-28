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
 * Se activa condicionalmente solo si barberturno.google.habilitado es true y provee
 * el ClientRegistrationRepository y su resolutor de peticiones de autorización.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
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
     * @param clientId identificador de cliente OAuth de Google
     * @param clientSecret secreto de cliente OAuth de Google
     * @return repositorio en memoria con el registro de cliente configurado
     */
    @Bean
    @ConditionalOnProperty(prefix = "barberturno.google", name = "habilitado", havingValue = "true")
    public ClientRegistrationRepository clientRegistrationRepository(
            @Value("${barberturno.google.client-id:}") String clientId,
            @Value("${barberturno.google.client-secret:}") String clientSecret) {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Google OAuth2 está habilitado pero faltan client-id o client-secret.");
        }
        ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .scope("openid", "email", "profile")
                .build();
        return new InMemoryClientRegistrationRepository(google);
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
