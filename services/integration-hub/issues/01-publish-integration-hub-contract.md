# 01: Publish the integration-hub contract (13 ports, callback intake, hub events)

**Requirements:** INT-001

**What to build:** Before any implementation, publish the integration-hub contract through a contract branch so every business service can code against provider-neutral ports. It defines one internal API per capability (IdentityVerification, CreditBureauEnquiry, CreditBureauFile, Payout, Collection, AccountNameLookup, StatementFetch, Sms, Email, RegulatorySubmission, FiuSubmission, Insurance, ScreeningLists), each with a provider-neutral request/response model and the single outcome taxonomy, plus the inbound callback endpoint the simulators call, the binding administration API, and the D-06 hub event schemas.

**Blocked by:** None (can start immediately)

**Status:** ready-for-agent

- [ ] OpenAPI 3.1 file for integration-hub published under the integration-hub contracts area (base path per §18.1), internal-only, client-credentials JWT required
- [ ] INT-001: one port per capability, all 13 listed, each with a provider-neutral request and response model — no provider names, provider-specific fields or simulator concepts in any port model
- [ ] INT-001: every port response uses one outcome taxonomy: ACCEPTED, SUCCEEDED, FAILED (with a provider-neutral reason code from a published code list), UNKNOWN, UNAVAILABLE
- [ ] Every port response and every record-bearing payload carries `provider_mode` (SIMULATED in this edition) and the provider reference
- [ ] Inbound callback endpoint specified per provider profile (signature header, acknowledgement response, deadline semantics)
- [ ] Binding administration endpoints (per MFI and capability: provider profile, mode, endpoint, credential reference) specified; `live` mode documented as reserved and rejected
- [ ] Every state-changing POST/PATCH declares Idempotency-Key; errors are RFC 9457 problem+json with stable codes listed (e.g. binding mode rejected, binding missing, circuit open, signature invalid)
- [ ] Event JSON Schemas for hub.CrbDisputeReceived, hub.ComplaintReferralReceived, hub.SubmissionAcknowledged, hub.SubmissionRejected, hub.ClaimDecisionReceived, hub.ScreeningListPublished, hub.SmsDeliveryReport, hub.PaymentReversalReported (payloads per D-06), on the chassis event envelope
- [ ] `reporting-view.yaml` published (stable columns for provider call and metering facts)
- [ ] Contract branch flow: CONTRACTS-INDEX updated, new CC section in the ledger with one PENDING line per consumer (customer-origination, loan-servicing, collections, compliance-reporting, aml, notifications, payment-tracker, documents, provider-sim, qa-e2e, and any other port caller)
