# aml – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Customer due diligence screening against sanctions/PEP lists, risk rating, event-driven transaction monitoring, MLRO cases with tipping-off controls, STR filing to the FIU.

---

### 12.6 AML / CFT and FIU reporting

- **FR-CMP-050** Customer due diligence at onboarding (FR-MEM-005):
  sanctions lists (UN, and lists the FIU designates; OI-14), PEP list,
  adverse match review by MLRO. Risk rating per member (low, medium,
  high) from configurable factors (PEP, sector, cash intensity,
  geography). In this edition the sanctions and PEP lists are synthetic
  lists served by SIM-LIST, including deliberate near-matches to
  exercise MLRO review.

- **FR-CMP-051** Transaction monitoring rules on events (CDC-fed):
  repayment far above instalment, early full repayment of large loans
  shortly after disbursement, repeated third-party payers, cash receipts
  above a threshold, structuring below threshold, payout beneficiary not
  the borrower. Thresholds configurable per MFI.

- **FR-CMP-052** Alerts become cases for the MLRO: investigation notes,
  documents, decision (no_action, monitor, str_filed). Cases and STR
  existence are visible only to MLRO and designated deputies; staff are
  never told (tipping-off control).

- **FR-CMP-053** STR filing to the FIU in the FIU's format and channel
  (goAML or as prescribed, OI-14), with submission evidence. Record
  retention per AML law (OI-06). In this edition STRs go to SIM-FIU in
  the SMSS interim goAML-style schema (SIM-011).

- **FR-CMP-054** Scope of AML obligations varies by MFI category; the
  profile switches rules on per MFI (WP2 §10).
