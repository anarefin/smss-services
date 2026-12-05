# payment-tracker – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Every money movement with ptx_id, attempts and the three independent facts (accepted, settled, reconciled); attempt state machine; per-provider finality rules; no blind resend.

---

### 13.3 Payment tracker (call)

- **FR-SHR-040** Holds every outgoing and incoming money movement with
  ptx_id, direction, MFI, purpose (loan_payout, collateral_refund,
  overpayment_refund, collection), amount, channel, beneficiary or
  payer, and attempts.

- **FR-SHR-041** Three independent facts per payment:
  instruction_accepted (with provider reference), settled (authoritative
  evidence: callback with final status, or status query result, or
  statement line), reconciled (matched to statement by Finance). Each
  fact records source and time.

- **FR-SHR-042** Attempt states: created, sent, accepted, unknown,
  succeeded, failed, reversed. A new attempt is allowed only when all
  earlier attempts are failed with provider evidence.

- **FR-SHR-043** Provider-specific settlement and finality rules are
  configuration per provider (which callback status is final, reversal
  window). Each simulated provider profile carries its own finality
  rules (SIM-010).

### 16.3 Payout attempt (Payment tracker)

| From              | Trigger                               | To        |
|-------------------|---------------------------------------|-----------|
| created           | sent to provider                      | sent      |
| sent              | provider acknowledges                 | accepted  |
| sent, accepted    | timeout or no final status            | unknown   |
| unknown, accepted | status query / callback success       | succeeded |
| unknown, accepted | status query / callback final failure | failed    |
| succeeded         | provider reversal evidence            | reversed  |

A new attempt for the same ptx_id may be created only when every
previous attempt is failed.
