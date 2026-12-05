# SMSS local stack (platform-compose, D-14 / D-15)

The whole backend runs from one Compose project, sized for a dev machine that gives Docker **16 GB RAM and 8 cores**.
This stack is for exploring features, not load testing.

## Start
```bash
cp deploy/.env.example deploy/.env            # optional; defaults work without it
./gradlew bootJar                             # builds build/libs/app.jar for every service on the host
docker compose -f deploy/docker-compose.yml up -d --build
docker compose -f deploy/docker-compose.yml ps   # wait until services show "healthy" (~1–2 min)
```
Extra profiles: `COMPOSE_PROFILES=obs` adds OTel, Prometheus, Grafana, Loki and Tempo. `COMPOSE_PROFILES=av` adds ClamAV, or use `obs,av` for both.

Rebuild a single service:
```bash
./gradlew :services:finance:bootJar && docker compose -f deploy/docker-compose.yml up -d --build finance
```
Start only what you need, e.g. `docker compose -f deploy/docker-compose.yml up -d postgres finance`.

## Endpoints on the host
| What | URL |
|---|---|
| Any service via APISIX | `http://localhost:9080/<service>/...`, e.g. `/finance/actuator/health` |
| Keycloak admin | http://localhost:8180 (admin/admin) |
| Temporal UI | http://localhost:8233 (namespace `smss`) |
| Vault (dev mode) | http://127.0.0.1:8200 (token `smss-dev-root`) |
| S3 object store (RustFS) | http://127.0.0.1:9000, console :9001 |
| Reposilite (Maven repo for chassis/loan-math) | http://localhost:8084 |
| PostgreSQL | `127.0.0.1:5432` db `smss`; each service has its own role and schema (`<service_name>` / `smss_dev`) |
| Reporting PostgreSQL | `127.0.0.1:5433` db `smss_reporting` |
| Grafana / Prometheus (`obs`) | http://localhost:3000, http://127.0.0.1:9090 |

Services publish no host ports. You reach them through APISIX. They sit only on the `smss-internal` network, which is `internal: true` and therefore has no egress (INT-005).

## Memory budget
| Group | Cap |
|---|---|
| 18 services × 320 MB (SerialGC, C1 only, lazy init, Hikari pool 3) | ≈ 5.8 GB |
| Default infra: Postgres ×2, Keycloak, Temporal + UI, APISIX + etcd, Vault, RustFS, Reposilite | ≈ 3.0 GB |
| `obs` profile | ≈ 1.0 GB |
| `av` profile (ClamAV) | 1.5 GB |
| **Total, all profiles** | **≈ 11.3 GB** |

## Publishing the libraries (D-16)
```bash
docker compose -f deploy/docker-compose.yml up -d reposilite
./gradlew :libs:smss-chassis:publish -PsmssRepoUser=smss -PsmssRepoPassword=smss-dev-token
```
After that, a service uncomments the pinned `com.smss:smss-chassis:<version>` dependency in its own `build.gradle.kts`.

## Known dev-edition shortcuts (owner: platform-compose)
- **Object store:** RustFS stands in for MinIO, because MinIO stopped publishing public images. Any S3 client works against it.
- **Temporal:** uses `temporalio/auto-setup:1.29.7`, the last auto-setup tag. Moving to `temporalio/server` plus an admin-tools schema job is a later task.
- **Vault:** runs in dev mode (in-memory). Keycloak has no realm yet (`keycloak/import/` is empty). APISIX routes have no JWT plugin yet.
- **Not built yet:** pgBackRest backups, Grafana dashboards, alerts and the CI pipeline. HA and DR are out of scope for this edition (D-14).
