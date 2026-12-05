package com.smss.chassis.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * NFR-OPS-001: Prometheus scrapes {@code /actuator/prometheus} on the internal Compose network without a
 * token (platform-compose prometheus.yml, job smss-metrics), so a service that installs
 * {@link ServiceSecurity} must leave that path open, or every service shows its metrics as down. APISIX
 * routes only {@code /api/<service>/*}, so actuator paths are not reachable from outside.
 */
class ServiceSecurityPublicPathsTest {

    @Test
    void NFR_OPS_001_prometheusScrapePathIsOpenNextToHealthAndInfo() {
        assertTrue(ServiceSecurity.PUBLIC_PATHS.contains("/actuator/prometheus"));
    }

    @Test
    void NFR_OPS_001_noOtherActuatorPathIsOpen() {
        assertEquals(
                Set.of("/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus"),
                Set.copyOf(ServiceSecurity.PUBLIC_PATHS));
    }
}
