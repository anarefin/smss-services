# 06: Liabilities and GL tie-out with the validation report document

**Requirements:** §23.2 Liabilities, §23.2 GL tie-out

**What to build:** After a full load, migration-service ties customer liabilities to the segregated bank balance and the loan subledger to the GL, checks the opening trial balance balances, and produces the validation report (every check, every difference, every block) stored as a document. Liability or GL failures block certification.

**Blocked by:** #05 History-mode loan replay through smss-loan-math and DPD comparison; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] Liabilities: Given the sum of cash collateral and compulsory savings does not equal the segregated bank balance, when validated, then certification is blocked (FR-PLT-020) and the shortfall is never written off automatically.
- [ ] GL tie-out: Given the loan subledger by class does not equal the GL control account, or the opening TB does not balance, when validated, then certification is blocked.
- [ ] The validation report lists every check in §23.2 with result and differences, is stored through documents and is versioned per batch; a batch with any unexplained difference is not "clean".
- [ ] A certification block raises exception.Raised (D-04) and is audited.
- [ ] ≥ 90 % line coverage on the service package.
