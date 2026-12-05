# 08: Officer cash custody, limit and hand-over

**Requirements:** FR-COL-020, FR-COL-021, FR-COL-023, FR-COL-024

**What to build:** Every field cash receipt increases the officer's custody balance, which the DFA can always show. The officer hands cash to the branch cashier (with denomination count) or deposits it to the MFI bank account or agent (with slip or agent reference); the hand-over reduces custody and is told to finance (CashHandedOver, and BankDepositRecorded for deposits, D-08). A configurable custody limit warns at 80% and blocks new field cash receipts above the limit until a hand-over is recorded. Custody is cleared when the bank deposit reconciles.

**Blocked by:** #04 Branch cash receipt captured, validated and emitted as PaymentReceived; finance#01 Publish the finance contract

**Status:** ready-for-agent

- [ ] FR-COL-020: each validated field cash receipt adds a custody-ledger entry for the officer; the custody balance endpoint returns the current total.
- [ ] FR-COL-021: a hand-over records type (branch cashier with denomination count, or bank/agent deposit with slip or agent reference), received by and time, and reduces custody; the borrower receipt, the custody entry and the deposit stay three separate records.
- [ ] FR-COL-023: custody limit per officer `[Default]` TZS 2,000,000 from the rule engine (key + version recorded); at 80% a warning is returned; a new field cash receipt that would exceed the limit is rejected with a stable problem+json code until a hand-over is recorded.
- [ ] FR-COL-024: a hand-over emits CashHandedOver (officer, amount, deposit ref) with the entity in one transaction; a bank deposit also emits BankDepositRecorded (branch, officer, amount, deposit slip ref).
- [ ] FR-COL-024: custody for a deposit is cleared only when the bank deposit reconciles (payments.PaymentSettled / reconciliation evidence), not when the slip is recorded.
- [ ] Hand-over POST requires `Idempotency-Key`; amounts are BigDecimal.
- [ ] RLS tests for custody-ledger and hand-over tables; tests named after each requirement ID.
