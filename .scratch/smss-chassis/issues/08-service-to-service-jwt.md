# 08: Service-to-service client-credentials JWT (outbound client and inbound verification)

**Requirements:** None in SPEC.md (D-14)

**What to build:** A service gets a pre-configured REST client that obtains and refreshes a Keycloak client-credentials token and propagates the correlation ID, and an inbound security setup that accepts only calls carrying a valid JWT, exposing the caller's identity, roles and tenant to the service.

**Blocked by:** #01 First published chassis artifact (0.1.0) with the public API surface and contract registry skeleton; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template

**Status:** ready-for-agent

- [ ] Outbound calls carry a valid client-credentials JWT, refreshed before expiry.
- [ ] Inbound calls without a valid token, or with a token from another realm, are rejected with problem+json.
- [ ] Caller roles and tenant from the token are available to the service layer.
- [ ] Correlation ID is propagated on outbound calls and appears in logs with the trace ID.
- [ ] Test against a Keycloak Testcontainer.
