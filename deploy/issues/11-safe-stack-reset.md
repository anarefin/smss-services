# 11: One-command stack reset that wipes every data store together and never touches Reposilite

**Requirements:** §21.5 (non-production environments; no requirement ID)

**What to build:** `deploy/scripts/reset.sh` returns the local stack to an empty state in one command. It stops every container in every profile and removes the data volumes of every store together (PostgreSQL and reporting PostgreSQL, the object store, etcd, the generated credentials and Vault tokens, backup work), because the stores describe the same books and must never be reset one at a time. It **never** removes `reposilite-data` (the published smss-chassis and smss-loan-math versions) and never runs a blanket `docker compose down -v` on project `smss`. Pattern taken from BitsPay `deploy/reset.sh`, adapted for the long-lived Reposilite container.

**Blocked by:** #02 Compose infrastructure stack with health checks and per-service entry template; #08 Environment profiles with simulated-time switch and data rules

**Status:** needs-triage

- [ ] `deploy/scripts/reset.sh` stops and removes every container in every profile (`--profile obs --profile av` and the profiles added by #10) except `reposilite`, then removes the listed data volumes by name.
- [ ] `reposilite-data` survives a reset; a test runs the script against a throwaway `-p` project and asserts the Reposilite volume and container are still there and every other data volume is gone.
- [ ] Observability history (`prometheus-data`, `alertmanager-data`, `oncall-data`, `statuspage-data`) is kept by default and removed only with `--include-obs`.
- [ ] The script refuses to run when the active env profile is `uat` or `preprod`, and asks for confirmation unless `--yes` is given.
- [ ] After a reset, `docker compose up -d` brings the stack back to healthy with all bootstrap one-shots completing (`service_completed_successfully`).
- [ ] `deploy/README.md` documents the script and states that `docker compose down -v` on project `smss` must not be used.

## Comments

- Source: BitsPay comparison, 2026-12-06. BitsPay runs `docker compose --profile minimal --profile core --profile seed down -v` (rule BP-DEP-006: never reset one store alone). A plain copy would wipe smss's Reposilite, which already happened once on 2026-12-05.
