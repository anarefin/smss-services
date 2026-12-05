# 11: BoT regulatory change submissions workflow

**Requirements:** FR-INS-013

**What to build:** An MFI user starts a tracked regulatory change submission of one of the 2026 Guidance Note types (CEO or board change, branch opening/relocation/closure, ownership change, foreign borrowing, name change, non-Tanzanian employment, lending policy and loan form changes, digital platform closure, deletion of an incorrectly submitted return). Each submission records the signed letter, supporting documents, submission date, BoT reference and decision, and its reference can then satisfy the approval-reference checks on branches, staff and lending policy.

**Blocked by:** #06 MFI profile and organisation tree (regions, branches, centres); documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-INS-013: every listed submission type can be created from a template and moves through a tracked status (draft, submitted, decided)
- [ ] FR-INS-013: a submission stores signed letter and supporting documents (via documents), submission date, BoT reference and decision
- [ ] A decided-approved submission's BoT reference can be used by the branch, staff and lending-policy checks
- [ ] Open question: exact form layouts follow BoT templates not yet received (OI-04); templates are loaded as data when received, and no layout is invented
- [ ] Idempotency-Key on create and status changes; RLS test on submission tables; audit record on every status change
