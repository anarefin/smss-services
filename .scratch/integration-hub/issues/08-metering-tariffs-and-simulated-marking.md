# 08: Per-MFI metering with tariff table and SIMULATED marking

**Requirements:** INT-006, INT-007

**What to build:** Every provider call, including simulator calls, is metered per MFI and priced from a configurable tariff table per provider profile, and the daily totals are published as platform.UsageReported so institution-iam can build cost-allocation statements before real prices exist. Every record produced through a simulator — payment attempts, KYC results, CRB reports, SMS, emails, submissions, statements — carries provider_mode = SIMULATED, so downstream screens, PDFs and exports can watermark it and such records can never move into a live-bound environment.

**Blocked by:** #06 Payout port tracer — payout, name lookup, status query and evidence to payment-tracker; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] INT-006: each outbound port call increments a meter for (MFI, provider profile, capability, date)
- [ ] INT-006: tariff table per provider profile is configurable data (no hard-coded prices); price changes are effective-dated and audited; money as NUMERIC(18,2)
- [ ] INT-006: a daily platform.UsageReported per MFI and meter carries quantity, date and tariff profile (D-23), written through the outbox
- [ ] INT-007: every port response, hub event and stored record produced through a simulator carries provider_mode = SIMULATED; a contract test fails any port response missing it
- [ ] INT-007: the watermark text "SIMULATED – not a real transaction or regulatory submission" is defined as a constant shared via the contract so documents and web-workspace render it identically
- [ ] Open question: where the INT-007 rule "SIMULATED records can never be migrated into an environment bound to live providers" is enforced (migration-service import guard, hub binding switch, or both)
- [ ] RLS test for meter and tariff tables; tests named after INT-006 and INT-007
