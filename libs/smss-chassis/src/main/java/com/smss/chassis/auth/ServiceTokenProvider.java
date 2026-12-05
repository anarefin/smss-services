package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;
import java.net.URI;

/**
 * Keycloak client-credentials access token for service-to-service calls (D-14), obtained and
 * refreshed before expiry. Build one with {@link #clientCredentials} from the service's Keycloak
 * client (Vault {@code secret/smss/<service>}: {@code oauth2.client-id}, {@code oauth2.client-secret},
 * {@code oauth2.token-uri}) and hand it to {@link ServiceRestClients#configure}.
 */
@Api(stability = Stability.INCUBATING, since = "0.1.0", ticket = "smss-chassis#08")
public interface ServiceTokenProvider {

    /** A currently valid access token, without the "Bearer " prefix. */
    String accessToken();

    /**
     * Client-credentials tokens from {@code tokenUri} for {@code clientId}, cached and refreshed
     * {@link ClientCredentialsTokenProvider#DEFAULT_REFRESH_SKEW} before expiry, on the system clock.
     */
    static ServiceTokenProvider clientCredentials(URI tokenUri, String clientId, String clientSecret) {
        return new ClientCredentialsTokenProvider(tokenUri, clientId, clientSecret);
    }

    /** Placeholder kept from 0.1.0: every call throws NotYetImplementedException. Use {@link #clientCredentials}. */
    static ServiceTokenProvider unimplemented() {
        return Unimplemented.of(ServiceTokenProvider.class, "service-to-service auth", "smss-chassis#08");
    }
}
