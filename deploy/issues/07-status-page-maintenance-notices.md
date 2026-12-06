# 07: Per-MFI status page, incident notices and planned-maintenance announcements

**Requirements:** NFR-OPS-003, NFR-AVL-002

**What to build:** Each MFI can see a status page showing the health of the services it uses and any open incident notices. Planned maintenance is scheduled only outside 22:00–05:00 EAT windows as configured and announced at least 5 days ahead on the same page; an incident record captures the evidence an MFI needs for its BoT-reportable incident procedure.

**Blocked by:** #05 Alerting with on-call routing and availability measurement

**Status:** done

- [x] A status page per MFI shows current component health derived from the monitoring stack and lists open and recent incidents; an MFI sees only its own notices and platform-wide ones (NFR-OPS-003).
- [x] Incident notices can be created, updated and closed by SSE operations; each keeps timeline and evidence references for the MFI's incident procedure.
- [x] A maintenance announcement is refused if it is less than 5 days ahead or falls outside the permitted window; window and notice period are configurable (NFR-AVL-002).
- [x] The status page and its data are served from inside the Compose network and pass the no-egress test.
- [ ] Open question: NFR-AVL-002 says maintenance is "outside 22:00–05:00 EAT"; confirm whether maintenance is allowed only inside 22:00–05:00 (night window) or only outside it.
  *Unticked:* still open; the developer chose no default reading. The window is configurable (`SMSS_MAINTENANCE_WINDOW_START_EAT` / `_END_EAT`, may wrap midnight) and ships unset, so every announcement is refused with `MAINTENANCE_WINDOW_NOT_CONFIGURED` until a profile sets it (22:00/05:00 for the night reading, 05:00/22:00 for the day reading). The `statuspage` entry in `deploy/docker-compose.yml` flags this.

## Implementation notes
- `deploy/statuspage/statuspage.py` (stdlib Python, 48 MB, `smss-internal` only, profile `obs`); APISIX route `/api/status/*` in `deploy/apisix/routes.sh`; volume `statuspage-data`.
- Tests: `python3 -m unittest discover -s deploy/statuspage -p 'test_*.py'` (20 tests, named NFR_OPS_003_* / NFR_AVL_002_*); `deploy/scripts/statuspage-test.sh` (static: unit tests + Compose model for every profile + route + no-egress coverage); `STATUSPAGE_LIVE=1 STATUSPAGE_PROJECT=<running project>` adds the live egress/gateway checks. `deploy/scripts/no-egress-test.sh` now includes `statuspage` as a workload.
- The live stage has not been run yet; the orchestrator runs it on a running `obs` stack.

## Review fixes
- `do_GET` answers any unexpected error with a problem+json 500 `INTERNAL_ERROR`.
- The JWT verifier fails closed: an empty `JWT_ISSUER` or `JWT_AUDIENCE` stops the status page from starting.
- Stored Idempotency-Key answers expire after `STATUSPAGE_IDEMPOTENCY_TTL_HOURS` (24) and are capped at `STATUSPAGE_IDEMPOTENCY_MAX_KEYS` (10000).
- README: with the `obs` profile off, APISIX still routes `/api/status/*` and answers 502/503; accepted and documented.
