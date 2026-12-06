# 08: Disclosure, signing and payout release

**Requirements:** UI for FR-ORG-040, FR-ORG-041, FR-ORG-042, FR-ORG-043, FR-ORG-044, FR-ORG-050, FR-ORG-051, FR-ORG-052, FR-ORG-053, FR-ORG-054, FR-ORG-055, FR-ORG-056, FR-ORG-057, FR-ORG-058

**What to build:** For an approved application, staff generate the KFS and agreement in the borrower's language, record signatures in the required order (KFS first, then agreement; guarantor disclosures), and release the payout with a second approver after the beneficiary check. They can follow payout status including payout_pending and unknown outcomes, record a cash payout at the branch, and cancel an approved loan that was never paid out.

**Blocked by:** #07 Loan application capture, appraisal and decision; customer-origination#01 Publish the customer-origination contract; payment-tracker#01 Publish the payment-tracker contract (OpenAPI, event schemas, LoanPayout activities, reporting view)

**Status:** ready-for-agent

- [ ] KFS and agreement generated and previewed in the chosen language; the agreement sign action is disabled until the KFS is signed, and the server's INVALID_TRANSITION is shown if forced.
- [ ] Signature capture by scanned wet signature or thumbprint upload; each signed document shows its version and SHA-256 hash; a re-sign creates a new version.
- [ ] Payout release requires a second approver (inbox); the beneficiary-check result is shown before release.
- [ ] Payout status shows payment-tracker facts; an unknown outcome is shown as pending with no retry button that could pay twice.
- [ ] Cash payout at branch is recorded by the cashier with an `Idempotency-Key`; cancellation follows the server's maker-checker.
