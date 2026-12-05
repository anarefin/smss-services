# 04: MFI opt-in per indicator set and minimum-group rule

**Requirements:** FR-CMP-062

**What to build:** An MFI records (and can withdraw) its written opt-in per indicator set; without it, no borrower-level or MFI-identifying data from that MFI leaves into sector outputs. Sector users see aggregated, anonymised indicators across MFIs, and MFI-level figures only when a group has at least 5 MFIs.

**Blocked by:** #03 Anonymised sector dataset; documents#01 Publish the documents contract; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-CMP-062: opt-in recorded per MFI and indicator set with written evidence (document ref), who and when; Idempotency-Key required; audit record written; table has `mfi_id`, RLS and RLS test
- [ ] Given an MFI has not opted in for an indicator set, when the indicators are built, then none of its MFI-identifying data appears in that set (aggregate inclusion behaviour per open question below)
- [ ] MFI-level figures are shown only for groups of at least 5 MFIs [Default] – value from the rule engine with key and version recorded; smaller groups return suppressed with a stable code
- [ ] Withdrawal takes effect from the next build and is audited
- [ ] Open question: does a non-opted-in MFI still contribute to sector-wide aggregate totals, or is it excluded entirely?
- [ ] Open question: who the SSE/TAMFI/TAMIU/FSDT users are and how they access outputs (role in the web workspace, export) given no egress outside Compose
- [ ] Tests named after FR-CMP-062
