# 14: Operator runbook and a demo override that exposes only the gateway

**Requirements:** §21.5 (Demo environment; no requirement ID)

**What to build:** Two things, both taken from BitsPay (`deploy/RUNNING.html`, `docs/prod-deployment.html`).
1. `deploy/RUNNING.md`: a step-by-step runbook a new developer can follow from an empty machine. It covers prerequisites and the memory budget, building jars, `.env` and the env profile, starting `minimal` or `core`, waiting for bootstrap one-shots, a readiness check loop over every service, rebuilding one service, resetting between suites (#11), and troubleshooting. Troubleshooting must cover the stale jar: `up --build` does not rebuild the jar, so run `./gradlew :services:<name>:build` first. `README.md` links to it.
2. `deploy/docker-compose.demo.yml`: an override for the Demo environment, used as `docker compose -f docker-compose.yml -f docker-compose.demo.yml`. It sets `ports: !reset []` on every service, so APISIX is the only published port (TLS), and adds an APISIX route rule that returns 404 for `/actuator/**` except `/actuator/health`. The base Compose file is not edited.

**Blocked by:** #10 `minimal` and `core` Compose profiles with optional dependencies; #11 One-command stack reset that wipes every data store together and never touches Reposilite

**Status:** needs-triage

- [ ] A developer who has not used the repo before follows `deploy/RUNNING.md` from a clean checkout to a healthy `minimal` stack without other help (dry run recorded in the MR).
- [ ] The readiness loop in the runbook is a script (`deploy/scripts/stack-ready.sh`) that exits non-zero naming every service that is not ready.
- [ ] With the demo override, `docker compose config` shows a published port only on APISIX; a test asserts it.
- [ ] Through APISIX under the demo override, `/…/actuator/health` answers and any other actuator path returns 404.
- [ ] The runbook warns that Docker-published ports bypass host firewalls (ufw), which is why the override removes them, and that `reset.sh` does not know the overlay.
- [ ] Requires Compose ≥ 2.24.4 (for `!reset`); the runbook states it.

## Comments

- Source: BitsPay comparison, 2026-12-06. BitsPay uses Caddy as its only entry point; smss already has APISIX, so no new proxy is added.
