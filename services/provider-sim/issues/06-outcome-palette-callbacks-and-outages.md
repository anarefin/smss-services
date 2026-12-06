# 06: Outcome palette, signed callback delivery to the hub and outage windows

**Requirements:** SIM-004

**What to build:** Give every request-and-response capability the full set of outcomes a real provider can produce, driven by the scenario engine: success, business failure with a provider reason code, timeout with no response while the operation still completes behind it, delayed response, duplicate callback, late callback after the status query resolved, out-of-order callbacks, malformed or unsigned callback, HTTP 5xx, and an outage window in which every call fails fast. Callbacks are delivered to the hub's callback endpoint, signed per provider profile. Operators open and close outage windows per provider profile through the console.

**Blocked by:** #05 Scenario engine with rules, one-off overrides and deterministic outcomes; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] SIM-004: each outcome in the list is selectable by rule or override for any capability and covered by a test
- [ ] SIM-004: timeout outcome returns no response to the caller while the underlying operation is still recorded as succeeded or failed in the simulator's own state, so a later status query reflects it
- [ ] SIM-004: delayed response latency is configurable per rule/profile
- [ ] SIM-004: duplicate, late and out-of-order callbacks are delivered as specified; malformed and unsigned callbacks are produced on request; normal callbacks carry a valid HMAC-SHA256 signature for the provider profile
- [ ] SIM-004: `POST /sim/v1/outages` opens and `DELETE /sim/v1/outages/{id}` closes an outage window for a provider profile; during it every call to that profile fails fast; both require Idempotency-Key and are audited
- [ ] Callbacks go only to the hub callback endpoint (SIM-001); delivery attempts and results are kept in a per-MFI callback log with RLS (RLS test)
- [ ] Callback timing uses the simulated clock so the scenario replays deterministically (SIM-005)
- [ ] Open question: how the per-profile HMAC signing secret is shared between provider-sim and integration-hub (Vault path, onboarding)
- [ ] Tests named after SIM-004; coverage ≥90 % lines on the service package

## Comments

- BitsPay comparison, 2026-12-06. These are design notes; SPEC.md (SIM-004) takes precedence.
  - BitsPay's scenario modes map onto this palette: `FAIL` with `params.httpStatus` (400–599), `DELAY` with `delayMs`, `TIMEOUT` with `holdMs` capped at 30 s, `DROP_WEBHOOK` and `DUPLICATE_WEBHOOK`.
  - Its `TIMEOUT` cap keeps test threads from hanging. Consider a configurable ceiling for the timeout outcome here.
  - Webhooks are delivered by a separate service with retries (`WebhookDeliveryService`), so a dropped or delayed callback does not block the request thread.
