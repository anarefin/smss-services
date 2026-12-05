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
| Any service via APISIX (TLS, bearer JWT) | `https://localhost:9443/api/<service>/v1/...` (self-signed cert; plain `http://localhost:9080/api/...` redirects) |
| Keycloak admin | http://localhost:8180 (admin/admin), realm `smss` |
| Temporal UI | http://localhost:8233 (namespace `smss`) |
| Vault (dev mode) | http://127.0.0.1:8200 (token `smss-dev-root`) |
| S3 object store (RustFS) | http://127.0.0.1:9000, console :9001 |
| Reposilite (Maven repo for chassis/loan-math) | http://localhost:8084 |
| PostgreSQL | `127.0.0.1:5432` db `smss`; each service has its own role and schema (`<service_name>` / `smss_dev`) |
| Reporting PostgreSQL | `127.0.0.1:5433` db `smss_reporting` |
| Grafana / Prometheus (`obs`) | http://localhost:3000 (admin/admin; MFI viewers `mfi-<code>-viewer`), http://127.0.0.1:9090 |

Services publish no host ports. You reach them through APISIX. They sit only on the `smss-internal` network, which is `internal: true` and therefore has no egress (INT-005).

## Memory budget
| Group | Cap |
|---|---|
| 18 services × 320 MB (SerialGC, C1 only, lazy init, Hikari pool 3) | ≈ 5.8 GB |
| Default infra: Postgres ×2, Keycloak, Temporal + UI, APISIX + etcd, Vault, RustFS, Reposilite | ≈ 3.0 GB |
| `obs` profile (collector, Prometheus, blackbox, label proxy, Loki, Tempo, Grafana) | ≈ 1.1 GB |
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
- **Vault:** runs in dev mode (in-memory); `vault-bootstrap` reloads it on every `up`. Services use the dev root token in this edition.
- **ClamAV:** `clamav/clamav-debian` because the alpine `clamav/clamav` tag is amd64 only.
- **Not built yet:** pgBackRest backups, alerts and the CI pipeline. HA and DR are out of scope for this edition (D-14).
- **Container logs:** the OTel collector reads every container's Docker json-file log from `/var/lib/docker/containers` (read-only, runs as root). That works on Linux and Docker Desktop.

## Observability (`obs` profile, platform-compose#04, NFR-OPS-001)
| Piece | Where | What it does |
|---|---|---|
| `obs-bootstrap` (one-shot) | `obs/bootstrap.sh` | writes the Prometheus target list from `bootstrap/services.list`, so a service added from the template is scraped with no extra configuration; copies busybox for the health checks of the distroless images |
| Prometheus + blackbox-exporter | `prometheus/`, `obs/blackbox.yml` | jobs `smss-metrics` (`/actuator/prometheus`), `smss-readiness` and `smss-health` (probes); recording rules `smss:service_{metrics_up,ready,healthy,status}` |
| OTel collector | `otel/collector.yaml` | OTLP traces from services and the APISIX `opentelemetry` plugin go to Tempo; every container's stdout goes to Loki with `service_name` and the trace ID parsed from the log line |
| Grafana | `grafana/provisioning/`, `grafana/dashboards/` | dashboards as code: *Services overview*, *Service* (per service), *MFI business KPIs* (per MFI); a trace ID in Loki links to Tempo |
| Per-MFI organisations | `grafana/bootstrap.sh`, `grafana/mfis.list`, `prom-label-proxy` | one Grafana org per MFI whose Prometheus data source enforces `mfi_id`; viewer `mfi-<code>-viewer` (dev password `smss-dev-viewer`) |

Metric and log conventions, and the KPI series the dashboards read, are in `CONTRACTS.md`. Live acceptance test: `deploy/scripts/obs-smoke-test.sh` (run `./gradlew :services:aml:bootJar` first).

## Bootstrap (platform-compose#02)
| Piece | Where | What it creates |
|---|---|---|
| `credentials-init` (one-shot) | `bootstrap/credentials-init.sh` | Keycloak client secret per service + gateway TLS cert, in the `bootstrap-creds` volume (never in git) |
| Keycloak realm | `keycloak/import/smss-realm.json` | realm `smss`, role templates (§3.2), `smss-tenant` scope (`mfi_id`, `roles`, aud `smss`), one client-credentials client per service, `apisix-gateway` |
| PostgreSQL | `postgres/init/01-init.sh`, `postgres/scripts/` | per service: role (NOSUPERUSER, NOBYPASSRLS) + schema in `smss`. Level 3 MFI: `docker compose -f deploy/docker-compose.yml exec postgres sh /opt/smss/create-mfi-database.sh smss_mfi_<code>` |
| `vault-bootstrap` (one-shot) | `vault/bootstrap.sh` | `secret/smss/<service>` (DB, client, S3), `secret/smss/shared/field-encryption`, transit keys `smss-field-encryption` and `smss-field-search`, policy `smss-<service>` |
| `objectstore-bootstrap` (one-shot) | `objectstore/bootstrap.sh` | buckets `smss-audit-roots` (object lock), `smss-cdc-archive`, `smss-documents`, `smss-reports`, `smss-backups` |
| `apisix-routes` (one-shot) | `apisix/routes.sh`, `apisix/plugins/` | TLS cert, `/api/<service>/*` routes with JWT check and `smss-rate-limit` (per user and per MFI, 429 + Retry-After) |

Service list for all of the above: `bootstrap/services.list`. New service: add it there, then add its entry from `templates/service.compose.yml` (`scripts/new-service-entry.sh <service>`).

Environment profiles (§21.5): `docker compose --env-file deploy/profiles/<dev|test|uat|preprod|demo>.env -f deploy/docker-compose.yml up -d`.

Live acceptance test of the whole infrastructure (isolated project, shifted ports, removed afterwards):
`deploy/scripts/stack-smoke-test.sh` (`SMOKE_AV=1` adds ClamAV, `SMOKE_SERVICE=<service>` starts one service).
