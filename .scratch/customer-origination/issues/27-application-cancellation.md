# 27: Cancellation of unpaid or reversed approvals

**Requirements:** FR-ORG-058

**What to build:** An approved loan never paid out, or a payout reversed with provider evidence, can be cancelled under maker-checker; the application moves to cancelled and any collateral and cash collateral is released and returned.

**Blocked by:** #24 LoanPayout saga send and PayoutConfirmed; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] cancel allowed from approved through payout_pending only via an institution-iam task (not the maker) and only when no settled payout exists, or the payout is reversed with provider evidence
- [ ] Draft collateral and cash collateral released and returned; cancellation audited with before/after
- [ ] Idempotency-Key on cancel; tests named after FR-ORG-058
