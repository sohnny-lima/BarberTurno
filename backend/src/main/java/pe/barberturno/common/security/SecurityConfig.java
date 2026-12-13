package pe.barberturno.common.security;

import java.util.Optional;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import pe.barberturno.auth.google.OAuth2AuthorizationRequestCookieRepository;
import pe.barberturno.auth.google.GoogleOAuth2AuthorizationRequestResolver;
import pe.barberturno.auth.google.GoogleOAuth2SuccessHandler;
import pe.barberturno.auth.google.GoogleOAuth2FailureHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import pe.barberturno.common.web.SpaForwardFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.tenancy.*;
import pe.barberturno.billing.PoliticaPlan;
import org.springframework.security.web.context.SecurityContextHolderFilter;

/**
 * Autenticación JWT por cookie, CSRF SPA estable durante la sesión (DA-26) y permisos de rutas implementadas.
 * @author Sohnny Walter Lima Infanzón
 * @version 3.2
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    /**
     * Spring crea esta configuración al arrancar el contexto para registrar la cadena de filtros.
     */
    public SecurityConfig() {
    }

    /**
     * Conserva el cortafuegos estricto y expresa sus rechazos como el resto de errores de la API.
     * Las barras, puntos o porcentajes codificados pueden rechazarse antes de ResolutorNegocio.
     * @param respuestas escritor común de ProblemDetail sin trazas ni detalles del cortafuegos
     * @return personalización del error, sin relajar ninguna protección del cortafuegos
     */
    @Bean
    public WebSecurityCustomizer erroresDeRuta(RespuestaSeguridad respuestas) {
        return web -> web.requestRejectedHandler((request, response, excepcion) ->
                respuestas.escribir(request, response, ErrorCodigo.VALIDACION,
                        "La ruta de la petición no es válida."));
    }

    /**
     * Comparte la política XSRF-TOKEN entre el filtro SPA y la renovación explícita de login, registro y logout.
     * La cookie es legible por Angular, restringida al mismo sitio y segura según el perfil.
     * @param cookieSecure uso de HTTPS para la cookie, desactivado solo en desarrollo y pruebas locales
     * @return repositorio común con Path=/, SameSite=Strict y HttpOnly=false
     */
    @Bean
    public CookieCsrfTokenRepository csrfTokenRepository(
            @Value("${barberturno.seguridad.cookie-secure:false}") boolean cookieSecure) {
        var csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookieCustomizer(cookie -> cookie.path("/").sameSite("Strict").secure(cookieSecure));
        return csrf;
    }

    /**
     * Configura JWT por cookie sin sesiones HTTP y permisos §7.2; impone DEFAULT_CSRF_MATCHER también con JWT
     * para proteger toda escritura. Permite el GET público exacto de disponibilidad RF-07 y POST /api/reservas a CLIENTE o ADMIN (RF-08/18).
     * Conserva el token CSRF entre peticiones JWT; AuthController emite uno nuevo al cambiar la sesión (DA-26).
     * Permite reprogramación RF-09 y cancelación RF-10 solo a CLIENTE o ADMIN con CSRF. Autoriza los GET RF-11/13 por rol; el servicio impone propiedad y asignación en cada consulta.
     * Permite transiciones RF-12 solo a BARBERO o ADMIN; el servicio comprueba asignación y RN-12.
     * Permite auditoría RF-17 y avisos RF-16 con sesión; el servicio impone propiedad y asignación.
     * Autoriza el resumen RF-14, su exportación Excel DA-29 y gestión de usuarios RF-19 exclusivamente a ADMIN.
     * GET/PATCH de fichas admite solo el equivalente ADMIN de PROPIETARIO/ENCARGADO, con ámbito en el servicio.
     * Normaliza el prefijo antes de CSRF/autenticación. Registro de negocio es público; alta propia y
     * mis-negocios exigen identidad. RolNegocioFilter impone 403 sin papel local en operaciones protegidas.
     * Plataforma exige su rol global independiente; la suspensión conserva lecturas y rechaza escrituras.
     * Solo con twilio permite y exime de CSRF los POST exactos /api/twilio/webhook y /api/twilio/estado;
     * las variantes y rutas de negocio nunca heredan la exención.
     * Invitaciones: consulta y registro por token públicos, aceptación autenticada y gestión local solo ADMIN efectivo.
     * Equipo permite gestión ADMIN y salida propia del personal; el servicio distingue propietario y encargado.
     * Vínculo profesional exige sesión; el servicio impone perfil y membresía activos con 404, y conserva CSRF.
     * Configuración admite ADMIN efectivo y exige propietario vigente también en el servicio.
     * Notas de fichas exigen ADMIN; desde cita admiten BARBERO asignado, comprobado por el servicio.
     * La foto del profesional es pública como el listado; sus cambios exigen ADMIN con CSRF (V2-DA-179).
     * La proyección pública GET de negocio expone solo los parámetros aprobados en V2-DA-44.
     * Añade filtro de contraseña temporal y errores RFC 9457; borra BT_SESION ante fallos del token (DA-22).
     * Sirve GET/HEAD de la SPA fuera de prefijos técnicos, sin abrir API. Impone CSP sin scripts en línea,
     * estilos Angular/Material en línea y HSTS en HTTPS o prod (TLS terminado por el proxy).
     * @param contexto holder del negocio de cada petición
     * @param directorio resolución transaccional del slug antes de autenticar
     * @param entorno perfiles activos usados para imponer HSTS también detrás del proxy en prod
     * @param http constructor de la seguridad HTTP
     * @param converter revalidación de identidad
     * @param respuestas errores RFC 9457
     * @param cookies política compartida de borrado de sesión que conserva los atributos de emisión
     * @param csrf repositorio compartido de CSRF para la SPA y los cambios explícitos de sesión
     * @param politicaPlan evaluación de vigencia de suscripciones para escrituras
     * @param limitador límites de intentos de registro por IP y global (V2-DA-155)
     * @param apiDocsHabilitada habilitación de OpenAPI
     * @param swaggerHabilitado habilitación de Swagger
     * @param clientRegistrationRepository repositorio opcional de registros de cliente OAuth2
     * @param authorizationRequestRepository repositorio stateless de peticiones de autorización en cookie
     * @param authorizationRequestResolver resolutor opcional de autorización con PKCE y returnUrl
     * @param oauth2SuccessHandler manejador de éxito OAuth2 para casos A, B, C y D
     * @param oauth2FailureHandler manejador de cancelaciones y fallos OAuth2
     * @return cadena sin sesiones HTTP
     * @throws Exception si no se puede construir la cadena
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, Environment entorno, UsuarioJwtConverter converter,
            ContextoNegocio contexto, DirectorioNegocios directorio,
            RespuestaSeguridad respuestas, CookieSesion cookies, CookieCsrfTokenRepository csrf,
            PoliticaPlan politicaPlan, LimitadorRegistro limitador,
            @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsHabilitada,
            @Value("${springdoc.swagger-ui.enabled:false}") boolean swaggerHabilitado,
            Optional<ClientRegistrationRepository> clientRegistrationRepository,
            OAuth2AuthorizationRequestCookieRepository authorizationRequestRepository,
            Optional<GoogleOAuth2AuthorizationRequestResolver> authorizationRequestResolver,
            GoogleOAuth2SuccessHandler oauth2SuccessHandler,
            GoogleOAuth2FailureHandler oauth2FailureHandler) throws Exception {
        var entryPoint = (org.springframework.security.web.AuthenticationEntryPoint) (request, response, error) -> {
            if (error instanceof OAuth2AuthenticationException) {
                response.addHeader(HttpHeaders.SET_COOKIE, cookies.borrar().toString());
            }
            respuestas.escribir(request, response, ErrorCodigo.NO_AUTENTICADO, "Se requiere una sesión válida.");
        };
        var denegado = (org.springframework.security.web.access.AccessDeniedHandler) (request, response, error) ->
                respuestas.escribir(request, response, ErrorCodigo.PROHIBIDO, "No tiene permiso para realizar esta acción.");
        http.headers(cabeceras -> cabeceras
                .httpStrictTransportSecurity(hsts -> hsts
                        .requestMatcher(peticion -> peticion.isSecure() || entorno.acceptsProfiles(Profiles.of("prod")))
                        .maxAgeInSeconds(31536000).includeSubDomains(true))
                .contentTypeOptions(opciones -> {})
                .frameOptions(frame -> frame.deny())
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                        + "img-src 'self' data:; font-src 'self'; connect-src 'self'; base-uri 'self'; "
                        + "form-action 'self'; object-src 'none'; frame-ancestors 'none'")));
        http.sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .csrf(config -> config.spa().csrfTokenRepository(csrf)
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        .withObjectPostProcessor(new ObjectPostProcessor<CsrfFilter>() {
                            /**
                             * Restaura CSRF en toda escritura aun con bearer; evita la exclusión automática de
                             * solicitudes con JWT en cookie.
                             * @param filtro filtro CSRF no nulo creado por Spring Security
                             * @return mismo filtro con CSRF obligatorio en escrituras
                             */
                            @Override
                            public <O extends CsrfFilter> O postProcess(O filtro) {
                                // El resource server excluye bearer de CSRF por defecto.
                                // Con JWT en cookie toda escritura sigue necesitando CSRF.
                                // Los webhooks se autentican por firma; Twilio solo existe en su perfil.
                                filtro.setRequireCsrfProtectionMatcher(peticion -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(peticion)
                                        && !esWebhookWhatsApp(peticion)
                                        && !(entorno.acceptsProfiles(Profiles.of("twilio")) && esWebhookTwilio(peticion)));
                                return filtro;
                            }
                        }))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(errores -> errores.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(denegado))
                .oauth2ResourceServer(server -> server
                        .bearerTokenResolver(new CookieBearerTokenResolver())
                        .authenticationEntryPoint(entryPoint).accessDeniedHandler(denegado)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter)));
        clientRegistrationRepository.ifPresent(repo -> http.oauth2Login(oauth2 -> oauth2
                .clientRegistrationRepository(repo)
                .authorizationEndpoint(auth -> {
                    auth.authorizationRequestRepository(authorizationRequestRepository);
                    authorizationRequestResolver.ifPresent(auth::authorizationRequestResolver);
                })
                .successHandler(oauth2SuccessHandler)
                .failureHandler(oauth2FailureHandler)));
        http.addFilterBefore(new ResolutorNegocio(contexto, directorio, respuestas,
                        entorno.acceptsProfiles(Profiles.of("twilio"))), SecurityContextHolderFilter.class)
                .addFilterAfter(new LimitadorRegistroFilter(limitador, respuestas), CsrfFilter.class)
                .addFilterAfter(new PasswordTemporalFilter(respuestas), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new RolNegocioFilter(contexto, respuestas, directorio, politicaPlan), PasswordTemporalFilter.class)
                .addFilterAfter(new SpaForwardFilter(), AuthorizationFilter.class)
                .authorizeHttpRequests(permisos -> {
                    permisos.requestMatchers("/api/plataforma", "/api/plataforma/**").hasRole("ADMIN_PLATAFORMA");
                    permisos.requestMatchers(SpaForwardFilter::esRecursoPublico).permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll();
                    permisos.requestMatchers(HttpMethod.HEAD, "/actuator/health").permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/api/whatsapp/webhook").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/whatsapp/webhook").permitAll();
                    if (entorno.acceptsProfiles(Profiles.of("twilio"))) {
                        permisos.requestMatchers(SecurityConfig::esWebhookTwilio).permitAll();
                    }
                    if (apiDocsHabilitada) {
                        permisos.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**").permitAll();
                    }
                    if (swaggerHabilitado) {
                        permisos.requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    if (clientRegistrationRepository.isPresent()) {
                        permisos.requestMatchers("/oauth2/authorization/**", "/login/oauth2/code/**").permitAll();
                    }
                    permisos.requestMatchers(HttpMethod.GET, "/api/auth/proveedores", "/api/auth/google/pendiente").permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/api/planes").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/registro", "/api/registro-negocio",
                            "/api/registro/google", "/api/auth/login",
                            "/api/auth/logout", "/api/auth/google/vincular", "/api/auth/recuperacion",
                            "/api/auth/recuperacion/validar", "/api/auth/recuperacion/confirmar").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/auth/google/vinculacion", "/api/auth/google/vincular/confirmar").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/auth/sesion", "/api/sesion").permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/api/mis-negocios").authenticated();
                    permisos.requestMatchers(HttpMethod.POST, "/api/mis-negocios").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/suscripcion").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/suscripcion/cancelacion").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/invitaciones/{token}").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/invitaciones/{token}/registro").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/invitaciones/{token}/aceptacion").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/invitaciones").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/equipo").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/configuracion").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PUT, "/api/configuracion").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PATCH, "/api/equipo/{id}/rol").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/equipo/{id}/revocacion").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/equipo/salida").hasAnyRole("ADMIN", "BARBERO");
                    permisos.requestMatchers(HttpMethod.POST, "/api/invitaciones").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.DELETE, "/api/invitaciones/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/clientes/alta").authenticated();
                    permisos.requestMatchers(HttpMethod.PUT, "/api/auth/password").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/perfil").authenticated();
                    permisos.requestMatchers(HttpMethod.PUT, "/api/perfil").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/servicios").permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/api/negocio").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/servicios").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PUT, "/api/servicios/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PATCH, "/api/servicios/{id}/estado").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/barberos").permitAll();
                    permisos.requestMatchers(HttpMethod.GET, "/api/barberos/{id}/foto").permitAll();
                    permisos.requestMatchers(HttpMethod.PUT, "/api/barberos/{id}/foto").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.DELETE, "/api/barberos/{id}/foto").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/barberos").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PUT, "/api/barberos/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PATCH, "/api/barberos/{id}/estado").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/barberos/{id}/jornadas").hasAnyRole("ADMIN", "BARBERO");
                    permisos.requestMatchers(HttpMethod.PUT, "/api/barberos/{id}/jornadas").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/barberos/{id}/bloqueos").hasAnyRole("ADMIN", "BARBERO");
                    permisos.requestMatchers(HttpMethod.POST, "/api/barberos/{id}/bloqueos", "/api/bloqueos/lote").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.DELETE, "/api/bloqueos/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/disponibilidad").permitAll();
                    permisos.requestMatchers(HttpMethod.POST, "/api/reservas").hasAnyRole("CLIENTE", "ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/reservas/mias").hasRole("CLIENTE");
                    permisos.requestMatchers(HttpMethod.GET, "/api/reservas").hasAnyRole("BARBERO", "ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/reservas/{id}").authenticated();
                    permisos.requestMatchers(HttpMethod.PUT, "/api/reservas/{id}/nota-cliente").hasAnyRole("BARBERO", "ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/reservas/{id}/cancelacion", "/api/reservas/{id}/reprogramacion").hasAnyRole("CLIENTE", "ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/reservas/{id}/transiciones").hasAnyRole("BARBERO", "ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/reservas/{id}/auditoria").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/notificaciones", "/api/notificaciones/conteo").authenticated();
                    permisos.requestMatchers(HttpMethod.POST, "/api/notificaciones/{id}/lectura", "/api/notificaciones/lectura").authenticated();
                    permisos.requestMatchers(HttpMethod.GET, "/api/reportes/resumen", "/api/reportes/resumen.xlsx").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/usuarios").hasRole("ADMIN");
                    permisos.requestMatchers("/api/whatsapp/vinculo-profesional").authenticated();
                    permisos.requestMatchers("/api/whatsapp/conversaciones", "/api/whatsapp/conversaciones/**").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/clientes/{id}/anonimizar").hasRole("ADMIN");
                    // Lista de Clientes (V2-DA-136): el servicio exige además PROPIETARIO o ENCARGADO.
                    permisos.requestMatchers(HttpMethod.GET, "/api/clientes").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.GET, "/api/clientes/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PATCH, "/api/clientes/{id}").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PUT, "/api/clientes/{id}/nota").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.POST, "/api/usuarios/{id}/restablecer-password").hasRole("ADMIN");
                    permisos.requestMatchers(HttpMethod.PATCH, "/api/usuarios/{id}/estado").hasRole("ADMIN");
                    permisos.anyRequest().denyAll();
                });
        return http.build();
    }

    private static boolean esWebhookTwilio(jakarta.servlet.http.HttpServletRequest peticion) {
        return "POST".equals(peticion.getMethod()) && ("/api/twilio/webhook".equals(peticion.getServletPath())
                || "/api/twilio/estado".equals(peticion.getServletPath()));
    }

    /** Notificación de Meta con autenticación propia, cuya exención permanece exacta. */
    static boolean esWebhookWhatsApp(jakarta.servlet.http.HttpServletRequest peticion) {
        return "POST".equals(peticion.getMethod()) && "/api/whatsapp/webhook".equals(peticion.getServletPath());
    }
}
