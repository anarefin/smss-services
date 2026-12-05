package com.smss.chassis.auth;

import com.smss.chassis.Api;
import com.smss.chassis.Stability;
import com.smss.chassis.internal.Unimplemented;

/**
 * Keycloak client-credentials access token for service-to-service calls (D-14), obtained and
 * refreshed before expiry. The pre-configured outbound REST client arrives with smss-chassis#08.
 */
@Api(stability = Stability.UNIMPLEMENTED, since = "0.1.0", ticket = "smss-chassis#08")
public interface ServiceTokenProvider {

    /** A currently valid access token, without the "Bearer " prefix. */
    String accessToken();

    /** Placeholder until smss-chassis#08 ships: every call throws NotYetImplementedException. */
    static ServiceTokenProvider unimplemented() {
        return Unimplemented.of(ServiceTokenProvider.class, "service-to-service auth", "smss-chassis#08");
    }
}
