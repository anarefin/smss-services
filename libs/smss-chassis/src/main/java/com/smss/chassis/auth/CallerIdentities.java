package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.problem.ApiProblemException;
import com.smss.chassis.problem.ProblemCodes;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * The verified caller of the current request, for the service layer (D-14, §18.1). Filled by the
 * security setup of {@link ServiceSecurity}; roles are the token's realm roles ({@value #ROLES_CLAIM}),
 * the tenant its {@value #MFI_ID_CLAIM} claim (which {@link CallerContextFilter} also puts into
 * {@code TenantContext}).
 */
@Api(stability = Stability.INCUBATING, since = "0.3.0", ticket = "smss-chassis#08")
public final class CallerIdentities {

    /** Claim with the caller's realm roles (Keycloak scope {@code smss-tenant}). */
    public static final String ROLES_CLAIM = "roles";

    /** Claim with the caller's tenant (Keycloak scope {@code smss-tenant}). */
    public static final String MFI_ID_CLAIM = "mfi_id";

    /** Claim with the Keycloak client id the token was issued to. */
    public static final String CLIENT_CLAIM = "azp";

    private CallerIdentities() {
    }

    /** The caller of the current request, or empty without a verified token. */
    public static Optional<CallerIdentity> current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwt && auth.isAuthenticated()) {
            return Optional.of(fromJwt(jwt.getToken()));
        }
        return Optional.empty();
    }

    /** The caller of the current request; 401 UNAUTHENTICATED problem when there is none. */
    public static CallerIdentity require() {
        return current().orElseThrow(() -> new ApiProblemException(401, ProblemCodes.UNAUTHENTICATED));
    }

    /**
     * Builds the identity from a verified token: {@code sub}, {@value #CLIENT_CLAIM} (else
     * {@code client_id}), {@value #ROLES_CLAIM} and {@value #MFI_ID_CLAIM}. A malformed mfi_id
     * throws {@link IllegalArgumentException}; {@link ServiceSecurity#jwtDecoder} rejects such tokens first.
     */
    public static CallerIdentity fromJwt(Jwt jwt) {
        String client = jwt.getClaimAsString(CLIENT_CLAIM);
        if (client == null) {
            client = jwt.getClaimAsString("client_id");
        }
        Set<String> roles = new LinkedHashSet<>();
        Object claim = jwt.getClaims().get(ROLES_CLAIM);
        if (claim instanceof Collection<?> values) {
            values.forEach(v -> roles.add(String.valueOf(v)));
        }
        String mfi = jwt.getClaimAsString(MFI_ID_CLAIM);
        UUID mfiId = mfi == null || mfi.isBlank() ? null : UUID.fromString(mfi);
        return new CallerIdentity(jwt.getSubject() == null ? "" : jwt.getSubject(), client == null ? "" : client,
                roles, mfiId);
    }
}
