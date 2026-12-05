# 09: Borrower balance-confirmation SMS with dispute keyword to complaint

**Requirements:** FR-MIG-011

**What to build:** Optionally, the operator launches a balance-confirmation campaign: each migrated borrower receives an SMS stating balance and next due, with a reply keyword to dispute. A dispute reply becomes a complaint case in compliance and is linked to the borrower's migrated loan for review before certification.

**Blocked by:** #08 MFI approval and promotion from staging to live through owners' import APIs; compliance-reporting#01 Publish the compliance-reporting contract; notifications#01 Publish the notifications contract: consumed-event subscriptions, template administration, delivery-status read API and reporting view

**Status:** ready-for-agent

- [ ] The campaign is optional per MFI and launched with an `Idempotency-Key`; relaunching with the same key sends no duplicate SMS.
- [ ] Each SMS states the borrower's balance and next due amount and date (from the migrated position) and the dispute keyword, in the borrower's language; it is sent only through the platform SMS path (integration-hub to SIM-SMS), never directly, and the record carries `provider_mode = SIMULATED`.
- [ ] Given a borrower replies with the dispute keyword, when the reply is received, then a complaint case is opened via compliance POST /complaints linked to member and loan, and the confirmation is marked disputed.
- [ ] Campaign and confirmation tables have `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY, with RLS tests.
- [ ] Open question: no contract carries an outbound SMS request from migration-service or an inbound SMS reply to it; blocked on the change requests raised in #01 (notifications / integration-hub).
- [ ] Open question: should the campaign run against staging (before promotion) or the promoted position; the SPEC does not say. Ordered after promotion here pending answer.
- [ ] Tests are named after FR-MIG-011; ≥ 90 % line coverage on the service package.
