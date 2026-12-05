package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.correlation.CorrelationIdFilter;
import com.smss.chassis.tenant.TenantResolver;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;

/**
 * Inbound security for a service (D-14): every call must carry a valid Keycloak JWT of realm
 * {@code smss} with audience {@value #DEFAULT_AUDIENCE}; anything else is answered 401/403 as
 * problem+json. A service writes:
 * <pre>{@code
 * @Bean
 * JwtDecoder jwtDecoder(@Value("${KEYCLOAK_ISSUER_URI}") String issuer, @Value("${KEYCLOAK_JWK_SET_URI}") String jwks) {
 *     return ServiceSecurity.jwtDecoder(issuer, jwks, ServiceSecurity.DEFAULT_AUDIENCE);
 * }
 *
 * @Bean
 * SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder) throws Exception {
 *     return ServiceSecurity.apply(http, decoder).build();   // or apply(http, decoder, tenantResolver)
 * }
 * }</pre>
 * and reads the caller with {@link CallerIdentities#current()} and the tenant with
 * {@code TenantContext.require()}. Health, info and Prometheus actuator endpoints stay open for the
 * Compose health check and the Prometheus scrape; restrict further with {@code authorizeHttpRequests} before {@code build()} if needed.
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public final class ServiceSecurity {

    /** Audience every SMSS token carries (Keycloak scope {@code smss-tenant}). */
    public static final String DEFAULT_AUDIENCE = "smss";

    /**
     * Paths reachable without a token: liveness/readiness, info, and the Prometheus scrape (NFR-OPS-001;
     * Prometheus scrapes on the internal network without a token, and APISIX routes only
     * {@code /api/<service>/*}, so actuator paths are not reachable from outside).
     */
    public static final List<String> PUBLIC_PATHS =
            List.of("/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus");

    private ServiceSecurity() {
    }

    /**
     * Decoder that accepts only tokens signed by a key of {@code jwkSetUri}, issued by exactly
     * {@code issuerUri} (another realm is refused), unexpired, for {@code audience}, and with a
     * well-formed {@code mfi_id} when present. {@code jwkSetUri} may differ from the issuer host (in
     * Compose: issuer {@code http://localhost:8180/realms/smss}, keys from {@code http://keycloak:8080}).
     */
    public static JwtDecoder jwtDecoder(String issuerUri, String jwkSetUri, String audience) {
        Objects.requireNonNull(issuerUri, "issuerUri");
        Objects.requireNonNull(audience, "audience");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(Objects.requireNonNull(jwkSetUri, "jwkSetUri")).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuerUri), audienceValidator(audience), tenantClaimValidator()));
        return decoder;
    }

    /** {@link #apply(HttpSecurity, JwtDecoder, TenantResolver)} without a tenant directory check. */
    public static HttpSecurity apply(HttpSecurity http, JwtDecoder decoder) throws Exception {
        return apply(http, decoder, null);
    }

    /**
     * Stateless JWT resource server: CSRF and sessions off, {@link #PUBLIC_PATHS} open, every other
     * request authenticated; realm roles as {@code ROLE_<role>} authorities (so {@code hasRole} works);
     * 401/403 as problem+json ({@link ProblemSecurityHandler}); {@link CorrelationIdFilter} first and
     * {@link CallerContextFilter} (token tenant into {@code TenantContext}, checked with
     * {@code resolver} unless {@code null}) after authentication.
     */
    public static HttpSecurity apply(HttpSecurity http, JwtDecoder decoder, TenantResolver resolver) throws Exception {
        Objects.requireNonNull(decoder, "decoder");
        ProblemSecurityHandler problems = new ProblemSecurityHandler();
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName(CallerIdentities.ROLES_CLAIM);
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(PUBLIC_PATHS.toArray(String[]::new)).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .addFilterBefore(new CorrelationIdFilter(), SecurityContextHolderFilter.class)
                .addFilterAfter(new CallerContextFilter(resolver), BearerTokenAuthenticationFilter.class);
    }

    private static OAuth2TokenValidator<Jwt> audienceValidator(String audience) {
        return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(audience)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
                        "The token is not for this audience", null));
    }

    private static OAuth2TokenValidator<Jwt> tenantClaimValidator() {
        return jwt -> {
            Object mfi = jwt.getClaims().get(CallerIdentities.MFI_ID_CLAIM);
            if (mfi == null) {
                return OAuth2TokenValidatorResult.success();
            }
            try {
                UUID.fromString(String.valueOf(mfi));
                return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException e) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
                        "The token's mfi_id is malformed", null));
            }
        };
    }
}
