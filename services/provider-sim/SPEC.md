# provider-sim – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Provider Simulator Suite: NIDA, CRB A/B, five mobile-money profiles, banks/TIPS, SMS, email, BoT, FIU, insurer, sanctions/PEP lists, with independent ledgers, scenario engine, determinism, console API and simulated time.

---

### 19.2 Provider Simulator Suite

- **SIM-001** provider-sim is a separate deployable service with its own
  schema (sim). It accepts calls only from the integration hub and calls
  only the hub's callback endpoint. It never reads or writes an SMSS
  business schema, and it is built with the same stack and engineering
  standards as other services (21.2, 21.4).

- **SIM-002** Each simulator keeps its own state, as a real counterparty
  would: identity registry, credit histories, wallets and float
  balances, bank accounts and ledgers, message outboxes, submission
  inboxes. Statements are generated from the simulator's own ledger,
  never from SMSS data, so SMSS reconciliation is tested against an
  independent source. A payout the simulator recorded as succeeded
  appears on its statement even if SMSS never received the callback.

- **SIM-003** Scenario engine. The outcome of each simulated operation
  is decided by rules evaluated in order: (1) a one-off override queued
  for a specific reference through the console or API; (2) a scenario
  rule matching the request (for example MSISDN, NIDA number, account
  number, paybill or file name); (3) the provider profile's default
  behaviour, with an optional configured random failure rate. The
  default rules in 19.4 are seeded in every non-production environment
  and can be extended.

- **SIM-004** Every request-and-response capability can produce:
  success; business failure with a provider reason code; timeout with no
  response while the operation still succeeds or fails behind it;
  delayed response (configurable latency); duplicate callback; late
  callback after a status query has already resolved; out-of-order
  callbacks; malformed or unsigned callback; HTTP 5xx; and an outage
  window during which every call fails fast.

- **SIM-005** Determinism. With the same seed, rules and inputs a
  simulator returns the same outcomes and provider references, so every
  scenario test replays exactly in CI.

- **SIM-006** Simulator console (a section of the admin console) and
  REST API (19.5) to: view and reset state per MFI; manage scenario
  rules and one-off overrides; trigger inbound events (C2B payments,
  bank credits, bounced deposits, provider reversals, CRB disputes, BoT
  complaint referrals, insurer claim decisions); view outboxes and
  inboxes; download generated statements and files; open and close
  outage windows. Access is limited to the sim_operator role and
  test-automation clients; every action is audited (FR-SHR-070).

- **SIM-007** Simulated time. All services and simulators read time
  through one clock abstraction. In Dev, Test and Demo the clock can be
  advanced per environment (for example by 30 days) so accrual, DPD,
  notice clocks, statements and month-end can be shown without waiting.
  Time only moves forward, every change is audited, and the clock is
  fixed to real time in UAT and pre-production.

- **SIM-008** Synthetic data only. Simulators are seeded by generators
  producing synthetic Tanzanian data: Kiswahili and English names,
  20-digit NIDA numbers in a reserved test range, MSISDNs in the 2557
  format flagged as test numbers, TZS amounts and Tanzanian regions and
  districts. No real personal data is loaded into a simulator.

- **SIM-009** Load mode. Simulators sustain the NFR-CAP figures (at
  least 300 C2B payments per second for 15 minutes and 50 payouts per
  second) so performance tests run against them.

- **SIM-010** Each simulated provider profile carries finality rules
  (which callback status is final, whether status query is available,
  reversal window, settlement lag), so FR-SHR-043 is exercised with
  different provider behaviours. The five mobile money profiles ship
  with deliberately different rules.

- **SIM-011** Interim formats. Where BoT, the bureaux or the FIU have
  not issued a format (OI-04, OI-12, OI-14), SMSS defines an interim
  format, versioned in the repository. The SMSS generator and the
  simulator validator both use it. When the official specification
  arrives, both are switched to it as template and schema work (OI-25).

Acceptance (SIM-002): Given SIM-MM is set to drop the callback for
payout P, which it records as succeeded, when the next wallet statement
is imported, then P appears as a statement line, the payment tracker
records settled from statement evidence, and the loan is activated with
the statement value date.

### 19.3 Simulator register

| ID                                                                            | Replaces                     | Ports                                                 | Simulated behaviour                                                                                                                                                                  | Seeded data                                                                                                           |
|-------------------------------------------------------------------------------|------------------------------|-------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------|
| SIM-NIDA                                                                      | INT-NIDA                     | IdentityVerification                                  | Demographic and biometric-match verification against a synthetic population registry; returns match score, name, date of birth, placeholder photo, reference                         | 5,000 synthetic citizens per environment \[Default\]                                                                  |
| SIM-CRB-A, SIM-CRB-B                                                          | INT-CRB-1, -2                | CreditBureauEnquiry, CreditBureauFile                 | Enquiry returns a PDF report and structured summary; accepts the monthly data file, validates it against the interim schema, returns acceptance and rejection files; raises disputes | Credit histories for the synthetic population: clean, thin file, active loans elsewhere, adverse listing, written off |
| SIM-MM (profiles sim-mpesa, sim-mixx, sim-airtel, sim-halopesa, sim-azampesa) | INT-MM                       | Payout, Collection, AccountNameLookup, StatementFetch | B2C payout with asynchronous callback and status query; C2B paybill payments; USSD push answered by a simulated customer; name lookup; daily wallet statements                       | Wallet registry with names; paybill and float per MFI                                                                 |
| SIM-BANK (profile per bank; TIPS route)                                       | INT-BANK                     | Payout, Collection, StatementFetch                    | Transfers with value date and same-day or next-day settlement; borrower deposits; bounced deposits; MT940 and CSV statements                                                         | Accounts per MFI including the segregated collateral account                                                          |
| SIM-SMS                                                                       | INT-SMS                      | Sms                                                   | Accepts messages, enforces sender ID and the 2-segment limit, returns delivery reports after a delay; outbox per MFI                                                                 | Undeliverable number ranges                                                                                           |
| SIM-EMAIL                                                                     | INT-EMAIL                    | Email                                                 | Built-in SMTP endpoint that captures every message; viewer per MFI; nothing is relayed                                                                                               | —                                                                                                                     |
| SIM-BOT                                                                       | INT-BOT                      | RegulatorySubmission                                  | Regulator inbox: accepts return files, validates structure against interim templates, issues an acknowledgement reference or a rejection with reason; injects complaint referrals    | Interim return templates (OI-04)                                                                                      |
| SIM-FIU                                                                       | INT-FIU                      | FiuSubmission                                         | Accepts STRs in the interim goAML-style schema; validates; returns an FIU reference or a rejection                                                                                   | Interim STR schema (OI-14)                                                                                            |
| SIM-INS                                                                       | INT-INS                      | Insurance                                             | Receives bordereaux and claims; acknowledges; claim decisions from the console; pays proceeds through SIM-BANK                                                                       | Master policies                                                                                                       |
| SIM-LIST                                                                      | Screening feeds (FR-CMP-050) | ScreeningLists                                        | Serves synthetic sanctions and PEP list versions; publishes a list update on demand                                                                                                  | Synthetic lists with deliberate near-matches                                                                          |

### 19.4 Default scenario triggers

These rules are seeded in every non-production environment so testers
and automated suites can reach each exception route without configuring
anything. Rules can be changed or extended per environment through the
console (SIM-003).

| Simulator          | Trigger                                                              | Outcome                                                                                    |
|--------------------|----------------------------------------------------------------------|--------------------------------------------------------------------------------------------|
| SIM-NIDA           | NIDA number ending 9001                                              | No record found                                                                            |
| SIM-NIDA           | Ending 9002                                                          | Demographic mismatch, match score 0.40 (process A, E1)                                     |
| SIM-NIDA           | Ending 9003 / 9004                                                   | Timeout / service unavailable (member stays kyc_pending)                                   |
| SIM-NIDA           | Any other number in the registry                                     | Match, score 0.95 or higher                                                                |
| SIM-CRB-A/B        | Person's seeded credit profile                                       | Report matching the profile (clean, thin, active elsewhere, adverse, written off)          |
| SIM-CRB-A/B        | NIDA number ending 9011 / 9012                                       | Enquiry timeout / bureau outage (FR-ORG-011 outage route)                                  |
| SIM-CRB-A/B        | Monthly file row with an invalid identity field                      | Row listed in the rejection file                                                           |
| SIM-MM payout      | Beneficiary MSISDN last three digits 000–899                         | Succeeded; final callback after 2 seconds \[Default\]                                      |
| SIM-MM payout      | 901 / 902                                                            | Failed: unregistered wallet / wallet limit exceeded                                        |
| SIM-MM payout      | 903                                                                  | Timeout, no callback; status query returns SUCCEEDED after 10 minutes                      |
| SIM-MM payout      | 904                                                                  | Timeout, no callback; status query returns FAILED                                          |
| SIM-MM payout      | 905                                                                  | Accepted, stays pending for 24 hours, then FAILED                                          |
| SIM-MM payout      | 906 / 907                                                            | Succeeded with duplicate callback / with callback arriving after the status query resolved |
| SIM-MM payout      | 908                                                                  | Succeeded, then provider reversal one hour later                                           |
| SIM-MM payout      | 910                                                                  | Succeeded, callback unsigned (hub rejects it; status query settles the payment)            |
| SIM-MM payout      | Amount above the MFI's simulated float                               | Failed: insufficient funds                                                                 |
| SIM-MM name lookup | MSISDN last three digits 909                                         | Registered name differs from the member name (process A, E4)                               |
| SIM-MM collection  | Payment to paybill 999999                                            | Callback for an unknown account (platform exception, FR-COL-011)                           |
| SIM-MM USSD push   | Payer MSISDN ending 2 / 3                                            | Customer declines / does not answer (timeout); any other ending approves                   |
| SIM-BANK           | Destination account ending 99                                        | Transfer rejected: account closed                                                          |
| SIM-BANK           | Console action on a deposit                                          | Bounced deposit; reversal line on the next statement (FR-LSV-027)                          |
| SIM-BANK           | Statement options                                                    | Duplicate line, unmatched line, or statement delayed by one day                            |
| SIM-SMS            | MSISDN ending 990–994 / 995                                          | Undelivered with final failed report / no delivery report (FR-SHR-052)                     |
| SIM-BOT, SIM-FIU   | File name containing REJECT, or a reject-next rule for an obligation | Rejection with reason; otherwise acknowledgement reference                                 |
| SIM-INS            | Claim with no console decision                                       | Stays pending; an auto-approve rule can be set per policy                                  |

### 19.5 Simulator API

All paths are on provider-sim, reachable only from the internal network
by the sim_operator role and test-automation clients. State-changing
calls follow 18.1 (idempotency key, problem+json errors).

| Method and path                                                               | Purpose                                                                  |
|-------------------------------------------------------------------------------|--------------------------------------------------------------------------|
| GET, POST, DELETE /sim/v1/rules                                               | Manage scenario rules (SIM-003)                                          |
| POST /sim/v1/overrides                                                        | Queue a one-off outcome for a reference (payout, enquiry, message, file) |
| POST /sim/v1/outages, DELETE /sim/v1/outages/{id}                             | Open or close an outage window for a provider profile                    |
| POST /sim/v1/mm/{profile}/c2b-payments                                        | A borrower pays to a paybill or till (single or batch)                   |
| POST /sim/v1/mm/{profile}/reversals                                           | Provider reverses an earlier transaction                                 |
| POST /sim/v1/bank/{profile}/credits, POST /sim/v1/bank/{profile}/bounces      | Borrower deposit or transfer; bounced deposit                            |
| GET /sim/v1/statements/{profile}/{account}?date=                              | Download a statement generated from the simulator ledger                 |
| GET /sim/v1/sms/outbox, GET /sim/v1/email/outbox                              | Inspect messages per MFI                                                 |
| GET /sim/v1/bot/inbox, GET /sim/v1/fiu/inbox, GET /sim/v1/crb/{profile}/inbox | Inspect submitted returns, STRs and bureau files                         |
| POST /sim/v1/bot/complaint-referrals, POST /sim/v1/crb/{profile}/disputes     | Inject a BoT complaint referral or a bureau dispute                      |
| POST /sim/v1/ins/claims/{id}/decision                                         | Insurer decides a claim (approve, partial, reject)                       |
| POST /sim/v1/lists/{list}/publish                                             | Publish a new sanctions or PEP list version                              |
| POST /sim/v1/clock/advance                                                    | Advance simulated time (Dev, Test, Demo only; SIM-007)                   |
| POST /sim/v1/reset?mfi=                                                       | Reset one MFI's simulator state to its seed                              |
