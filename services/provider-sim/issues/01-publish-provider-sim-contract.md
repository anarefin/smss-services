# 01: Publish the provider-sim contract (control API, simulated provider surfaces, interim formats)

**Requirements:** SIM-011

**What to build:** Before any implementation, publish the provider-sim contract through a contract branch so integration-hub, qa-e2e and the admin console can build against it. The contract has two faces: the `/sim/v1` control and inspection API from §19.5 (rules, overrides, outages, inbound-event triggers, outboxes/inboxes, statements, clock, reset), and the simulated provider-facing surfaces each simulator exposes to the hub (identity verification, bureau enquiry and file, payout/status query/name lookup, C2B and USSD push, bank transfer, statement fetch, SMS, email capture, BoT and FIU submission, insurer bordereau/claims, screening lists) together with the callback payloads and signing scheme the simulators send to the hub. It also versions the SMSS interim formats (BoT returns, CRB monthly file, goAML-style STR) in the repository, so the SMSS generators and the simulator validators use the same schema.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 file for provider-sim published under the provider-sim contracts area, covering every §19.5 path (base path per §18.1) plus every derived path needed by SIM-006 (state view per MFI, rule/override listing, outbox and inbox listings, statement and file download)
- [ ] Simulated provider-facing endpoints are specified per simulator in the §19.3 register (SIM-NIDA, SIM-CRB-A/B, five SIM-MM profiles, SIM-BANK incl. TIPS route, SIM-SMS, SIM-EMAIL, SIM-BOT, SIM-FIU, SIM-INS, SIM-LIST), in a provider-shaped (not SMSS-shaped) model so the hub's adapters do real mapping
- [ ] Callback payloads per simulator are specified, with HMAC-SHA256 signature per provider profile and the provider reference fields the hub needs (provider txn id, receiving account or shortcode, status, value date)
- [ ] Every state-changing POST declares the Idempotency-Key header; every error response is RFC 9457 problem+json with stable codes listed in the contract (e.g. for unknown profile, outage active, clock backwards, clock frozen in this environment, rule conflict)
- [ ] Access is declared as sim_operator role and test-automation client only; the contract states that provider-sim is absent in production
- [ ] SIM-011: interim formats for BoT returns (OI-04), CRB monthly data file and acceptance/rejection files (OI-12) and STR (OI-14) are published as versioned schemas in the repository, with a version identifier that both the SMSS generator and the simulator validator reference; switching to an official format (OI-25) is a new schema version, not a code change
- [ ] `reporting-view.yaml` published (stable column list; may declare that provider-sim contributes no reporting columns, with the reason)
- [ ] Events published (exception.Raised/Resolved, platform.UsageReported, audit records) and consumed (exceptions.StatusChanged) are referenced from the chassis-defined schemas, not redefined
- [ ] Contract branch flow followed: CONTRACTS-INDEX entry updated, a new CC section in the contract-change ledger with one PENDING line per consumer (integration-hub, qa-e2e, web-workspace)
