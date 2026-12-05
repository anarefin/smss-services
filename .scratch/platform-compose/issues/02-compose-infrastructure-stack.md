# 02: Compose infrastructure stack with health checks and per-service entry template

**Requirements:** §21.5 (environment table; no requirement ID)

**What to build:** One Docker Compose project that starts every infrastructure container named in D-14 – PostgreSQL (one instance able to host shared schemas, own schemas and own databases), a separate reporting PostgreSQL, Keycloak with a realm import, Temporal and its UI, APISIX with etcd and base routes, Vault with bootstrap secrets, MinIO with bootstrap buckets (including a WORM bucket with object lock), ClamAV – each with a health check. A service author adds one Compose entry from a template and the service can be built, started and redeployed alone against the infrastructure.

**Blocked by:** #01 Gradle root, build-logic convention plugins, version catalog template and local Maven repository

**Status:** ready-for-agent

- [x] Every D-14 infrastructure container starts from the one Compose project and reports healthy; the stack fits the documented developer machine budget.
- [x] Keycloak realm import creates the SMSS realm, the role templates and a client-credentials client per service, so services can obtain service-to-service JWTs (D-14).
- [x] Database bootstrap creates one schema and one non-superuser role per service, without BYPASSRLS (FR-PLT-011), and supports a level 3 MFI as its own database in the same instance.
- [x] Vault bootstrap provides per-service secrets and the keys smss-chassis field encryption needs; no secret is committed to the repository.
- [x] MinIO bootstrap creates the buckets services need, including a bucket with object lock for audit root hashes and an archive bucket for relay events.
- [x] APISIX terminates TLS and routes `/api/<service>/v1/...` to each service; rate limiting per user and per MFI returns 429 with Retry-After.
- [x] A Compose entry template gives each service its own build, health check on the readiness endpoint, and dependency only on infrastructure containers.
- [x] Environment profiles exist for Dev, Test/QA, UAT, Pre-production and Demo; only synthetic or anonymised data seeds are referenced (§21.5).
