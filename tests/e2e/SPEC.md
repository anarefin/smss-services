# qa-e2e – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Mandatory end-to-end scenario suites A–D plus restructure, month-end and onboarding; platform go-live acceptance; performance and DR evidence.

---

### 24.2 Mandatory end-to-end scenario suites (from WP2 exception routes)

| Suite                   | Scenarios                                                                                                                                                                                                                                                                                                                                                                                                                                                                                     |
|-------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| A Member to active loan | Happy path individual and group; E1 duplicate member / NIDA mismatch held; E2 refusal with notice inside 7 days and CRB only with consent; E3 approval expired, new KFS before agreement; E4 payout timeout with no blind resend, confirmed failure then new attempt on same ptx_id, beneficiary mismatch blocked                                                                                                                                                                             |
| B Collection to closure | E1 late sync credited on receipt date with no arrears created, duplicate notification removed; E2 partial (interest, fees, principal order), excess to liability, unidentified to suspense; E3 cash short at hand-over does not touch the loan; E4 DPD from oldest instalment, interest-only miss, group default; E5 recovery locked until notice + 14 days, collateral sale rules; E6 settled (declaration, 30-day release, collateral refund), written off (no auto-eligibility), cancelled |
| C Event to books        | E1 posting failure held and posted once after fix; E2 critical break blocks close; E3 item after close posts in open period with original value date and recalculates interest; E4 submitted return corrected via BoT procedure                                                                                                                                                                                                                                                               |
| D Branch day and DFA    | E1 officer reassigned with pending receipts; E2 device lost: block, rebuild, original syncs later without double posting; E3 sync conflict kept for supervisor; E4 cash shortage; E5 provisional close with independent approver blocks month-end when critical                                                                                                                                                                                                                               |
| Restructure             | Lending-policy criteria, maker-checker, new schedule version, classification held per FR-LSV-042                                                                                                                                                                                                                                                                                                                                                                                              |
| Month-end               | Classification freeze, provisioning journal, period close, BoT return generated from closed books, CRB file and rejection loop                                                                                                                                                                                                                                                                                                                                                                |
| Onboarding              | Admit, configure, migrate in both modes, certify, go live; liability shortfall blocks certification                                                                                                                                                                                                                                                                                                                                                                                           |

### 24.4 Go-live acceptance for the platform

- All suites in 24.2 and 24.3 passing on the release candidate.

- End-to-end proof on synthetic Tanzanian data against simulators, using
  a pilot MFI's own scenarios: origination, verified payout, activation,
  allocation, balanced accounting, reversal, reconciliation (INT-011).

- Every port passes its contract suite with the simulator adapter
  (INT-012), and the no-egress test passes in every environment
  (INT-005).

- Before an MFI transacts with real money, steps 1 to 4 of 19.8 are
  complete for every provider that MFI uses, and INT-011 is repeated on
  those live providers.

- Penetration test with no open critical or high findings.

- DR drill evidenced within RPO and RTO.

- Counsel sign-off of the Mainland rule set (OI-01); BoT approval of the
  cloud contract and policy obtained by each MFI (Cloud para. 10, 15;
  OI-24).

- Operations runbooks, on-call rota and support model in place.
