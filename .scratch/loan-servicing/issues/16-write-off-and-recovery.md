# 16: Write-off under maker-checker and post-write-off recovery

**Requirements:** FR-LSV-050, FR-LSV-051

**What to build:** The branch proposes write-off of a loan in Loss or with a documented reason; it is approved per lending-policy levels under maker-checker, moves the loan to written_off (off balance sheet), stops accrual and emits LoanWrittenOff. Later recoveries are allocated in the same order, emit RecoveryReceived as recovery income, and full recovery closes the loan as closed_written_off_recovered.

**Blocked by:** #04 Repayment allocation in strict order (including partial payments); #08 Daily classification, month-end freeze and group default; finance#01 Publish the finance contract

**Status:** ready-for-agent

- [ ] FR-LSV-050: A write-off request (Idempotency-Key required) is accepted only for loans in in_arrears or in_recovery that are classified Loss or carry a documented reason (death without insurance, fraud); otherwise problem+json with a stable code.
- [ ] FR-LSV-050: Approval level comes from lending policy (rule engine, rule key + version recorded; reg. 37(2)(p)); maker cannot approve own request; on approval the loan is written_off and LoanWrittenOff (amounts) emitted.
- [ ] FR-LSV-050: Open question: how loan-servicing verifies the full provision exists / waits for finance top-up (no finance API or event for provision status is in the contracts).
- [ ] FR-LSV-051: The contractual balance is kept for recovery; recoveries are allocated in the normal order and emit RecoveryReceived; recovery in full → closed_written_off_recovered with LoanClosed.
- [ ] Open question: trigger for active/in_arrears → in_recovery (§16.2 "recovery notice expired + recovery action"): collections.RecoveryNoticeIssued is not consumed by loan-servicing and no command is defined.
- [ ] Tests named after requirement IDs; ≥90 % line coverage on service package.
