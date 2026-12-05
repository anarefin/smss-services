# 21: Loan insurance setup, enrolment at payout, premiums and bordereau (feature flag)

**Requirements:** FR-SHR-100, FR-SHR-101, FR-SHR-103

**What to build:** Behind a per-MFI and per-product feature flag, staff configure insurers and master policies; loans are enrolled at payout, premiums charged and posted to an insurer payable, a monthly bordereau goes to SIM-INS through the integration-hub Insurance port, and premium remittance is tracked. Premium and cover terms are available so the KFS, agreement and EAR include a mandatory premium.

**Blocked by:** #03 Loan activation from payout, first schedule and loan view; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] FR-SHR-100: Insurer and policy setup records insurer, master policy number, cover type (credit-life, credit-life + disability), premium basis (% of principal, upfront or per instalment), cover term rules, commission rate; create/update requires Idempotency-Key.
- [ ] FR-SHR-101: Given the flag is on for the MFI and product, on activation the loan is enrolled (InsuranceEnrolled) and premium charged (InsurancePremiumCharged); with the flag off nothing happens.
- [ ] FR-SHR-101: A monthly bordereau is submitted via the hub Insurance port to SIM-INS; hub.SubmissionAcknowledged / SubmissionRejected update its status (rejection raises exception.Raised); remittance emits InsurancePremiumRemitted; records carry provider_mode = SIMULATED.
- [ ] FR-SHR-103: Premium and cover terms are exposed with the product/policy so the KFS and agreement show them and a mandatory premium is included in the EAR (smss-loan-math EAR, TV-EAR-01 style vector).
- [ ] FR-SHR-103: Open question: how customer-origination obtains premium/cover for KFS and EAR (no loan-servicing API or event for it in the contract; OI-15 scope pending).
- [ ] RLS test for each new table; tests named after requirement IDs; ≥90 % line coverage on service package.
