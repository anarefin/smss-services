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

### No egress (INT-005, platform-compose#03)
- Every workload (each `build:` service, including integration-hub and provider-sim; infrastructure images built here, such as `smss/postgres:dev`, carry the label `com.smss.role: infrastructure` and are not workloads) is on `smss-internal` only and publishes no port. APISIX is the only container that publishes a port on the host's network interfaces; the dev tools in the table above bind `127.0.0.1` only.
- Reposilite (build-time Maven mirror) is only on `smss-edge` and binds `127.0.0.1`. Image registries are internet hosts, used by the host's `docker build/pull`, never by a running workload. A port published on `0.0.0.0` can be reached from an internal network through its gateway IP, which is why mirrors must stay on loopback.
- **Dev only:** the `127.0.0.1` ports in the table above exist only in this local dev stack so developers can reach the tools from the host; no other environment publishes them.
- Infrastructure containers (PostgreSQL, Keycloak, Temporal, Vault, object store, Reposilite, Prometheus, APISIX and similar) also sit on `smss-edge`, a normal bridge network, so they can publish those host ports. That is allowed: D-14 / INT-005 restricts only workloads (the `build:` services), which stay on `smss-internal` only. Nothing on `smss-edge` calls outside hosts.
- New services from `templates/service.compose.yml` inherit `networks: [smss-internal]` from the `x-service` anchor. Don't add `networks:` or `ports:` to a service entry.
- Automated test: `deploy/scripts/no-egress-test.sh`. For every profile in `profiles/`, it checks the Compose model, then starts a probe on the workload network. The probe must fail to reach internet hosts (by IP and by name: public resolvers, Maven Central, Gradle plugins, Docker Hub, Quay, GitHub) and the build-time mirrors (by name, `host.docker.internal` and the network gateway). It must succeed against a positive-control listener on the same network, or the run is void. By default it uses an isolated project (`smss-noegress`) that is removed afterwards. Set `NOEGRESS_PROJECT=smss NOEGRESS_EXISTING=1` to probe the running stack. CI job: `ci/no-egress.gitlab-ci.yml`.

## Memory budget
| Group | Cap |
|---|---|
| 18 services × 320 MB (SerialGC, C1 only, lazy init, Hikari pool 3) | ≈ 5.8 GB |
| Default infra: Postgres ×2, Keycloak, Temporal + UI, APISIX + etcd, Vault, RustFS, Reposilite | ≈ 3.0 GB |
| Backup sidecars (`pgbackrest` 256 MB, `pgbackrest-reporting` 192 MB) | ≈ 0.45 GB |
| `obs` profile (collector, Prometheus, blackbox, label proxy, Loki, Tempo, Grafana; alerting: Alertmanager, pager, availability blackbox, postgres-exporter ≈ 0.2 GB; status page 48 MB) | ≈ 1.3 GB |
| `av` profile (ClamAV) | 1.5 GB |
| **Total, all profiles** | **≈ 12.1 GB** |

## Publishing the libraries (D-16)
```bash
docker compose -f deploy/docker-compose.yml up -d reposilite
./gradlew :libs:smss-chassis:publish -PsmssRepoUser=smss -PsmssRepoPassword=smss-dev-token
```
After that, a service uncomments the pinned `com.smss:smss-chassis:<version>` dependency in its own `build.gradle.kts`.

## Known dev-edition shortcuts (owner: platform-compose)
- **Object store:** RustFS stands in for MinIO, because MinIO stopped publishing public images. Any S3 client works against it.
- **Temporal:** uses `temporalio/auto-setup:1.29.7`, the last auto-setup tag. Moving to `temporalio/server` plus an admin-tools schema job is a later task.
- **Vault:** runs in dev mode (in-memory); `vault-bootstrap` reloads it on every `up`. Only `vault` and `vault-bootstrap` hold the root token; each service gets a periodic token bound to policy `smss-<service>`, mounted read-only at `/run/smss-vault/token` (`VAULT_TOKEN_FILE`) from its own subpath of the `vault-tokens` volume.
- **ClamAV:** `clamav/clamav-debian` because the alpine `clamav/clamav` tag is amd64 only.
- **Not built yet:** the CI pipeline. HA, the DR site and synchronous commit to a standby (NFR-AVL-007) are out of scope for this edition (D-14); see `backup/RUNBOOK.md` §7.
- **WAL archiving is synchronous** (`archive-async=n`): with async push, PostgreSQL 18 treats pgBackRest's forked worker as an untracked child and restarts the cluster.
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

## Alerting, on-call and availability (platform-compose#05, NFR-OPS-002 / NFR-AVL-001; profile `obs`)
Everything is code under `alerting/`. Parameters (`[Default]`s, OI-23) live in `alerting/params.env`. To override one per environment, set the same variable in `profiles/<env>.env` or the shell.
| Piece | Where | What it does |
|---|---|---|
| `alerting-config` (one-shot) | `alerting/render.sh`, `alerting/rules/*.yml` | renders rule templates with the parameters, and availability probe targets from `bootstrap/services.list`, into the `alerting-rules` volume that Prometheus loads |
| Alert rules | `rules/service-health.yml`, `errors.yml`, `relay.yml`, `availability.yml`, `oncall.yml`, `backup.yml` | service down / readiness failing / gateway down / DB down / WAL dropped by pgBackRest (P1); 5xx rate per service and APISIX route, relay backlog, replication-slot WAL retention > 10 GB [Default], inactive slot, entry point unavailable, WAL archive lag > `SMSS_ALERT_WAL_ARCHIVE_LAG_SECONDS` (60 s = RPO − archive_timeout) or archiving failing (P2, NFR-AVL-003; operational cluster, the exporter's only target); monitoring component down (P3) |
| Escalation | `rules/oncall.yml` | `P1Unacknowledged` fires when a P1 keeps firing for `SMSS_ALERT_P1_ACK_TARGET` (15m) |
| Alertmanager | `alerting/alertmanager/alertmanager.yml`; no host port | routes by severity: P1 → primary now (re-page every 5m), escalation → escalation tier, P2 → primary, P3 → ticket queue. Runs 24x7. Its API is unauthenticated, so it sits only on `smss-monitoring` (internal), which only Prometheus and the pager join. It sends webhooks with the `alertmanager` bearer token |
| On-call pager (simulated, INT-005) | `alerting/oncall/pager.py`, `rotation.json`, `principals.list`, http://127.0.0.1:9095 | records each page to the person on call (weekly rotation, Monday 08:00 EAT handover). Every call except `/healthz` and `/metrics` needs a bearer token. `credentials-init` generates one per principal into `bootstrap-creds` (`oncall/<principal>`). To acknowledge, run `T=$(docker compose -f deploy/docker-compose.yml exec -T oncall-pager cat /run/smss-creds/oncall/oncall-engineer-1); curl -XPOST -H "Authorization: Bearer $T" localhost:9095/ack -d '{"incident":"ServiceDown/aml"}'`. The pager records the authenticated principal as the acknowledger, silences the incident (page + escalation) in Alertmanager and records the time to acknowledge (`/incidents`, metrics `smss_oncall_p1_ack_seconds`, `smss_oncall_p1_acks_within_target_total`). Its networks are `smss-monitoring` and `smss-oncall-edge`; the second exists only for the 127.0.0.1 port |
| Probes | `alerting/blackbox/blackbox.yml`, `alerting/prometheus/scrape-alerting.yml` | readiness comes from #04's `smss-readiness` job (`ReadinessFailing` reads only that job; application scrapes drop any `probe` label and `probe_*` series, so an app cannot raise or mask it); availability of every `/api/<service>/v1/` through APISIX with TLS and a client-credentials JWT (Keycloak client `availability-probe`). Web targets go in `alerting/prometheus/availability-web.yml` once web-workspace has a route |
| Replication slots | `alerting/postgres-exporter/queries.yaml` | per-slot retained WAL, unconfirmed backlog and active flag, read from `pg_replication_slots` |
| Monthly report | `python3 deploy/alerting/availability_report.py --month 2026-11` | Markdown availability per entry point and endpoint for 06:00–22:00 EAT (target 99.5 %) and outside (99.0 % [Default]), with probe coverage. Prometheus keeps 35 days |

Test: `deploy/scripts/alerting-test.sh`. It renders the rules and runs the promtool rule unit tests (`alerting/tests/`), the amtool routing checks and the pager and report unit tests. It then runs NFR-OPS-002 live in an isolated project: stop a service, see the P1 page, see the escalation after a 1-minute ack target, then acknowledge. It also checks that an application container cannot reach Alertmanager or the pager and that an unauthenticated `/ack` or webhook is refused. `ALERTING_LIVE=0` runs the static stage only.

## Backups, point-in-time recovery and recovery evidence (platform-compose#06, NFR-AVL-003..007)
pgBackRest backs up both clusters (stanza `smss` for `postgres`, `smss-reporting` for `reporting-postgres`) to `s3://smss-backups` on the object store. Both clusters and the sidecars run `smss/postgres:dev` (`postgres/Dockerfile`: postgres:18-alpine + pgBackRest). Everything is under `backup/`. Parameters are `[Default]`s (OI-23): set the variable in `profiles/<env>.env` or the shell.
| Piece | Where | What it does |
|---|---|---|
| WAL archiving | `postgres` / `reporting-postgres` command, `backup/pgbackrest.sh` | `archive_command` pushes every WAL segment to all three repositories; `archive_timeout` = `SMSS_BACKUP_ARCHIVE_TIMEOUT` (240 s) is below the RPO `SMSS_BACKUP_RPO_SECONDS` (300 s, NFR-AVL-003) |
| Repositories | `x-pgbackrest-env` | `/daily`: daily full + WAL, PITR window `SMSS_BACKUP_PITR_DAYS` (35); `/monthly`: `SMSS_BACKUP_MONTHLY_RETENTION_DAYS` (366 days, time-based); `/yearly`: `SMSS_BACKUP_YEARLY_RETENTION_DAYS` (3653 days, time-based) |
| Sidecars `pgbackrest`, `pgbackrest-reporting` | `backup/sidecar.sh`, `backup.sh` | create the stanza, take a first full backup, then crond (EAT): daily full `SMSS_BACKUP_DAILY_CRON`, monthly `SMSS_BACKUP_MONTHLY_CRON`, yearly `SMSS_BACKUP_YEARLY_CRON`. The data directory is read-only, they reach PostgreSQL over the shared socket, sit on `smss-internal` only and publish no port |
| Monthly restore test | `backup/restore-test.sh` (`SMSS_RESTORE_TEST_CRON`) | PITR to a fresh restore point in a scratch instance, compares row counts of every table, and writes the evidence record (JSON, elapsed time vs `SMSS_RTO_TARGET_SECONDS`) to the sidecar volume and `s3://smss-backups/evidence/` |
| Single-MFI restore | `backup/restore-mfi.sh` | level 1 logical restore by `mfi_id`, level 2 schema restore, level 3 database restore, to any point in the window, extracted from a scratch instance |
| Object-store principals | `objectstore/users.sh`, `bootstrap/credentials-init.sh` | one key per cluster and role, limited to its own stanza's prefixes in `smss-backups`: `pgbackrest-<stanza>-archive` (mounted in the cluster; put/get, no delete) and `pgbackrest-<stanza>` (mounted in the sidecar; may expire). Each container mounts only its own (`objectstore-creds` subpath `backup/<principal>`). Expired objects stay as noncurrent versions for `SMSS_BACKUP_NONCURRENT_DAYS` (35) |
| Runbook, drill evidence pack | `backup/RUNBOOK.md`, `backup/evidence-pack-template.md` | full-stack recovery timed against the 4-hour RTO (NFR-AVL-004), BoT / MFI-board drill pack (NFR-AVL-005), NFR-AVL-007 recorded as a production target (D-14) |

Test: `deploy/scripts/backup-test.sh`. The static stage runs the `backup/lib.sh` unit tests, checks the Compose model (archiving, tiers, configurable values, secrets, networks), the restore-mfi plans and the runbook. The live stage runs in an isolated project (`smss-backup`, shifted ports): backups of all tiers, the restore test of both clusters, and PITR single-MFI restores at levels 1–3. `BACKUP_LIVE=0` runs the static stage only.

## Status page, incident notices and planned maintenance (platform-compose#07, NFR-OPS-003 / NFR-AVL-002; profile `obs`)
`statuspage/statuspage.py` is a stdlib Python container (48 MB cap) on `smss-internal` only. It publishes no port. Users reach it through APISIX at `https://localhost:9443/api/status/v1/...` with a Keycloak bearer JWT. The status page verifies the RS256 signature itself against the realm JWKS, with audience `smss` and issuer `KEYCLOAK_PUBLIC_URL/realms/smss`. It fails closed: with `JWT_ISSUER` or `JWT_AUDIENCE` empty it refuses to start.
- **Who sees what:** a user whose token carries `mfi_id` sees component health, plus the platform-wide notices and the notices addressed to their own MFI. The response never names the other MFIs on a notice, and an incident not addressed to the user's MFI returns 404. SSE operations (roles in `STATUSPAGE_OPERATOR_ROLES`, default `sse-platform-operator,sse-support-engineer`) see everything and can add `?mfi_id=` to preview one MFI's view. A token with neither `mfi_id` nor an operator role gets 403 `NO_TENANT`.
- **Component health:** one component per line of `bootstrap/services.list`, plus `apisix`. It is read from Prometheus: `up{job="smss-metrics"}` gives down, the readiness probe gives degraded, and no data gives unknown. A component under running maintenance shows `maintenance`.
- **API:** `GET status` (JSON) and `GET page` (HTML with no script and no external asset) both return the current view. `GET incidents/{id}` returns one incident. SSE operations use these POSTs: `incidents`, `incidents/{id}/updates`, `incidents/{id}/close`, `maintenance`, `maintenance/{id}/updates` and `maintenance/{id}/cancel`. Each POST needs an `Idempotency-Key`, and errors are `application/problem+json` with a stable `code`. An incident keeps a timeline (who, when, status, message), evidence references (Grafana, Loki or trace links, pager incident keys) and the incident-procedure fields: `bot_reportable`, `started_at`, `ended_at`, `duration_seconds` and `root_cause`. State is kept in the `statuspage-data` volume, with an append-only `events.jsonl`. Stored Idempotency-Key answers are replayed for `STATUSPAGE_IDEMPOTENCY_TTL_HOURS` (24) and at most `STATUSPAGE_IDEMPOTENCY_MAX_KEYS` (10000) are kept. Any unexpected error is answered as a problem+json 500 `INTERNAL_ERROR`.
- **Profile off:** APISIX always registers `/api/status/*` (routes.sh does not know which profiles run). Without the `obs` profile the upstream does not exist and the gateway answers 502/503 on that route. This is accepted: the status page is part of the monitoring stack and has nothing to show without it.
- **Maintenance rule (NFR-AVL-002):** an announcement is refused (422) if it starts less than `SMSS_MAINTENANCE_NOTICE_DAYS` ahead (5 [Default]). It is also refused if it does not lie wholly inside one daily occurrence of `SMSS_MAINTENANCE_WINDOW_START_EAT`–`SMSS_MAINTENANCE_WINDOW_END_EAT`; the window may wrap midnight. A reschedule is checked again. **The window is unset by default because of an open question** (`.scratch/OPEN-QUESTIONS.md`): it is not yet decided whether maintenance belongs inside or outside 22:00–05:00. Until a profile sets both values, every announcement is refused with `MAINTENANCE_WINDOW_NOT_CONFIGURED`.

Test: `deploy/scripts/statuspage-test.sh` runs the static stage: the unit tests and, for every profile, the Compose model (internal only, no port, memory cap, no outside host), the APISIX route and the no-egress coverage. `no-egress-test.sh` also holds `statuspage` to the workload rule. `STATUSPAGE_LIVE=1 STATUSPAGE_PROJECT=<running project>` adds a live stage against a running `obs` stack, which starts and stops nothing. It checks that internet targets are refused from inside the container while Prometheus and Keycloak answer, that health is read from Prometheus, and that the gateway returns 401 without a token and 403 `NO_TENANT` for a verified service token.

## Bootstrap (platform-compose#02)
| Piece | Where | What it creates |
|---|---|---|
| `credentials-init` (one-shot) | `bootstrap/credentials-init.sh` | Keycloak client secret per service + gateway TLS cert, in the `bootstrap-creds` volume (never in git) |
| Keycloak realm | `keycloak/import/smss-realm.json` | realm `smss`, role templates (§3.2), `smss-tenant` scope (`mfi_id`, `roles`, aud `smss`), one client-credentials client per service, `apisix-gateway` |
| PostgreSQL | `postgres/init/01-init.sh`, `postgres/scripts/` | per service: role (NOSUPERUSER, NOBYPASSRLS) + schema in `smss`. Level 3 MFI: `docker compose -f deploy/docker-compose.yml exec postgres sh /opt/smss/create-mfi-database.sh smss_mfi_<code>` |
| `vault-bootstrap` (one-shot) | `vault/bootstrap.sh` | `secret/smss/<service>` (DB, client, the service's own scoped S3 key), `secret/smss/shared/field-encryption`, transit keys `smss-field-encryption` and `smss-field-search`, policy `smss-<service>`, scoped token `vault-tokens:<service>/token` |
| `objectstore-bootstrap` (one-shot) | `objectstore/bootstrap.sh` | buckets `smss-audit-roots` (object lock; `AUDIT_ROOTS_LOCK_MODE`, default COMPLIANCE except in dev), `smss-cdc-archive`, `smss-documents`, `smss-reports`, `smss-backups` |
| `objectstore-users` (one-shot) | `objectstore/users.sh` | one user per service (access key = service name) with policy `smss-<service>-s3` limited to its buckets in `objectstore/service-buckets.list`; only audit writes `smss-audit-roots`; deletes and retention bypass denied to all |
| `apisix-routes` (one-shot) | `apisix/routes.sh`, `apisix/plugins/` | TLS cert, `/api/<service>/*` routes with JWT check and `smss-rate-limit` (per user and per MFI, 429 + Retry-After) |

Service list for all of the above: `bootstrap/services.list`. New service: add it there, then add its entry from `templates/service.compose.yml` (`scripts/new-service-entry.sh <service>`).

Environment profiles (§21.5): `docker compose --env-file deploy/profiles/<dev|test|uat|preprod|demo>.env -f deploy/docker-compose.yml up -d`.

### Environment profiles, simulated time and data rules (platform-compose#08)
| Profile | `SMSS_SIMULATED_TIME_ENABLED` (SIM-007) | `SMSS_DATA_SEED` (§21.5) |
|---|---|---|
| `dev` | `true` | `synthetic` |
| `test` | `true` | `synthetic-anonymised` (synthetic + irreversibly anonymised samples) |
| `demo` | `true` | `synthetic` |
| `uat` | `false` | `anonymised-consented` |
| `preprod` | `false` | `synthetic-production-sized` |

- The switch is one setting per environment, set only in the profile file and passed through the `x-service` anchor to every service, provider-sim included (default without a profile: dev, `true`). When `false`, the clock is real time and provider-sim must refuse `POST /sim/v1/clock/advance`; the clock itself (smss-chassis#11) and the endpoint (provider-sim) read this variable, they are not built here.
- No profile mounts production data: every bind mount comes from `deploy/` and every database URL points at a Compose database.
- Test: `deploy/scripts/env-profile-test.sh` (static checks for every profile, then a smoke test reading the switch inside provider-sim and aml containers; `ENVPROFILE_SMOKE=0` for static only; needs the `smss/<service>:dev` images).

Live acceptance test of the whole infrastructure (isolated project, shifted ports, removed afterwards):
`deploy/scripts/stack-smoke-test.sh` (`SMOKE_AV=1` adds ClamAV, `SMOKE_SERVICE=<service>` starts one service).
