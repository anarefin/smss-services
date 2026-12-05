# web-workspace – interface contracts

Extracted from SRS §18.2, §18.4 and §19. Full list: `../../contracts/CONTRACTS-INDEX.md`. Conventions: 00-common §18.1 and §18.3.

## APIs this package provides

None listed in §18.2. Every service still exposes `/events` (inbox endpoint for the relay) and health/readiness/metrics (NFR-OPS-001). Derive any further endpoints from SPEC.md and publish them before implementation.

## Events this package publishes

None in the §18.4 catalogue.

## Events this package consumes

None in the §18.4 catalogue.

## Synchronous dependencies (calls out)

- every service's public API through APISIX
- Keycloak (OIDC auth code + PKCE)
- provider-sim `/sim/v1/*` (simulator console, non-production only)

## Contract additions from DECISIONS.md (binding)


### Additional synchronous calls

- writes view/export audit records through the smss-chassis audit library (D-03)
