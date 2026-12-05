package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Identity of a verified inbound caller (user or service), taken from its JWT (D-14, §18.1: the
 * tenant comes from the token only). {@link CallerIdentities#current()} gives it to the service layer.
 *
 * @param subject  token subject
 * @param clientId Keycloak client id (azp)
 * @param mfiId    tenant of the caller, or {@code null} for a platform-level service caller
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#08")
public record CallerIdentity(String subject, String clientId, Set<String> roles, UUID mfiId) {

    public CallerIdentity {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(clientId, "clientId");
        roles = Set.copyOf(roles);
    }

    /** {@code true} when the token carries realm role {@code role} (for example "accountant"). */
    public boolean hasRole(String role) {
        return role != null && roles.contains(role);
    }
}
