# SMSS shared core – read this first

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). This file holds every part of the SRS that binds **all** work packages: scope and design principles, actors and permissions, the regulatory rule set, tenancy and isolation, state-machine rules, data and API conventions, the event envelope and full event catalogue, architecture and engineering standards, non-functional requirements, test levels, open items and glossary.

Text below is copied verbatim from the SRS; section numbers are the original ones so requirement IDs and cross-references still work. Each work package's `SPEC.md` contains only the sections that package owns. Where a section here names a requirement that one package implements on behalf of all (for example the tenant context resolver), the owner is listed in the table below.

## Binding decisions (read with this file)

`DECISIONS.md` (D-01 to D-34) closes every gap found when the SRS was split and **overrides** the text below where they differ. In short: the system runs on Docker Compose, not Kubernetes or Istio (D-14); one Gradle Kotlin-DSL repository with standalone Spring Boot services (D-15); shared code only as versioned artifacts pinned per service (D-16, D-17); audit via a per-service audit outbox (D-03); one exception event pair (D-04); inbound money flows hub → payment-tracker → collections (D-05); 50+ new events and 16 new APIs (D-01 to D-24); FR-DFA-004 deferred (D-26); every service uses a traditional layered structure (controller / service / repository / entity) with Spring Data JPA, records + MapStruct, and no DDD, CQRS or Spring Modulith (D-27 to D-32).

## Implementation owners for cross-cutting requirements

| Requirement(s) | Implemented by | Every other package must |
|---|---|---|
| FR-PLT-010–012 tenant context, RLS, zero rows without tenant | smss-chassis (library) | use the library; add RLS policy + test for every table |
| FR-PLT-013 tenancy move, FR-PLT-014 reference data | institution-iam | read reference data from the platform schema only |
| FR-PLT-015 cross-MFI tests in CI; §24.3 suite | qa-e2e (suite) + platform-compose (CI gate) | expose every endpoint to the isolation suite |
| FR-SHR-001–006 access control | each service enforces; institution-iam supplies identity data | enforce SoD, limits and scope in service layer and RLS |
| §17.1 conventions, outbox/inbox | smss-chassis | follow on every table |
| §18.1 API conventions, §18.3 envelope | smss-chassis | follow on every endpoint and event |
| §18.4 event catalogue | each producer publishes its JSON Schemas | consume only published schemas |
| §21.1 / 21.2 / 21.4 stack and standards | platform-compose + smss-chassis | build to them |
| §22.1 / 22.3 / 22.4 / 22.5 NFRs | every package in its own scope | meet targets that apply to it |
| §24.1 test levels | every package for unit / contract / component | — |
| BR-* rule set (§4.2) | rule-engine stores; the domain named in "Enforced by" enforces | call `POST /evaluate`, record rule key + version |

---

## 1. Document control and how to use this specification

This is the build specification for the Shared Microfinance Services
System (SMSS). The development team should be able to design, build and
test SMSS from this document alone. It turns the WP2 Business
Architecture v1.0 and the Solution Architecture V2 into numbered,
testable requirements. A requirement here overrides an earlier summary
only where this document says why. This edition (1.0-mock) is derived
from version 0.9 so that the full system can be built now, without any
outside organisation. Every external party (NIDA, credit bureaux, mobile
money operators, banks and TIPS, SMS and email providers, BoT, the FIU,
insurers and screening-list publishers) is replaced by an in-house
simulator behind the same adapter port a live provider will use later.
The business rules, calculations, data model, state machines, events and
non-functional requirements are unchanged. Section 1.4 lists every
change from version 0.9; section 19 specifies the simulators.

| Item             | Detail                                                                                                                                       |
|------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| Document         | SMSS Software Requirements Specification (SRS) – Simulated Integrations Edition                                                              |
| Version          | 1.0-mock, simulated integrations edition, derived from 0.9 (draft for review)                                                                |
| Integration mode | All outside organisations simulated in-house (section 19). No SMSS component calls a host outside the SMSS environment (INT-005).            |
| Prepared for     | Blessed Mind Company Limited (lead applicant), BRAC IT Services Limited (technology partner)                                                 |
| Programme        | FSDT Shared Microfinance Services System, on behalf of TAMFI and TAMIU                                                                       |
| Classification   | Confidential                                                                                                                                 |
| Baseline inputs  | WP2 Business Architecture v1.0 (24 Nov 2026); Solution Architecture V2; Regulatory Reports Needed, Tier 2; BoT Tier 2 register (14 Aug 2026) |

### 1.1 Source documents

| Ref    | Source                                                                                     | Used for                                                                             |
|--------|--------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------|
| SRC-01 | SMSS WP2 Business Architecture v1.0                                                        | Domains, record ownership, processes A–D, exceptions, business rules, LC-01 to LC-05 |
| SRC-02 | SMSS Solution Architecture V2 (11 slides)                                                  | Technology stack, service split, tenancy levels, deployment, integration pattern     |
| SRC-03 | Regulatory Reports Needed, Tier 2                                                          | Report catalogue, regulatory profile concept, export formats, questions for BoT      |
| SRC-04 | Microfinance (Non-Deposit Taking Microfinance Service Providers) Regulations 2019, GN 679  | Tier 2 rules (cited as "reg. n")                                                     |
| SRC-05 | BoT (Financial Consumer Protection) Regulations 2019, GN 884, as amended by GN 298 of 2025 | Consumer rules (cited as "FCP reg. n")                                               |
| SRC-06 | BoT (Credit Reference Bureau) Regulations, GN 416 of 2012                                  | Consent, data-provider duties, disputes (cited as "CRB reg. n")                      |
| SRC-07 | BoT Cloud Computing Guidelines for Financial Service Providers 2023                        | Data residency, security, contract and exit (cited as "Cloud para. n")               |
| SRC-08 | National Microfinance Policy 2017                                                          | Policy context: weak MIS, no central loan register                                   |
| SRC-09 | BoT register of Tier 2 MSPs, 14 Aug 2026                                                   | 3,252 operating and 53 non-operating providers; seed data for the MFI register       |

### 1.2 Requirement conventions

- Every requirement has a unique ID: \<TYPE\>-\<AREA\>-\<nnn\>, for
  example FR-ORG-012. IDs are never reused. A withdrawn requirement
  keeps its ID and is marked withdrawn.

- Types: FR functional, BR business rule (held in the rule engine), NFR
  non-functional, INT integration, RPT report, DFA field application,
  SIM provider simulator.

- Areas: PLT platform and tenancy, INS institution and branch, MIG data
  migration, MEM member and product, ORG origination and approval, LSV
  loan servicing and collateral, COL collections and field operations,
  FIN finance and accounting, CMP compliance and reporting, SHR shared
  services.

- "Shall" means mandatory. "Configurable" means each MFI sets the value
  within the limits the rule engine allows. "Optional module" means the
  MFI or the Shared Service Entity (SSE) switches it on.

- Acceptance criteria use Given / When / Then. A requirement is done
  only when every criterion passes in an automated test, or in a
  documented manual test where automation is impossible.

- Items still open carry an OI-nn reference to the open-items register
  (section 25). Legal questions keep the WP2 references LC-01 to LC-05.
  A value marked **\[Default\]** is a proposed value awaiting
  confirmation; build it as a configurable parameter.

### 1.3 Decisions taken for this specification

| Decision                                  | Effect on the build                                                                                                                                                                                                                                                                                                                                                                                                                        |
|-------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| External integrations: simulated          | No outside organisation is called. NIDA, credit bureaux, mobile money, banks and TIPS, SMS, email, BoT, FIU, insurers and sanctions/PEP lists are served by the in-house Provider Simulator Suite (section 19) behind the same adapter ports a live provider will use. Self-hosted platform software in 21.2 (Keycloak, Temporal, APISIX, PostgreSQL and the rest) is unchanged: it is infrastructure the team runs, not an outside party. |
| Market: Tier 2, Tanzania                  | Mainland Tier 2 (GN 679) is the baseline rule profile. Zanzibar Tier 2 is a second jurisdiction profile on the same platform. All regulatory values live in a rule engine keyed by jurisdiction and effective date, so another Tier 2 regime can be added as data, not code                                                                                                                                                                |
| Lending and accounting core: custom build | Loan Servicing & Collateral and Finance & Accounting are specified in full: data model, calculations, posting rules, APIs                                                                                                                                                                                                                                                                                                                  |
| DFA: full specification                   | The Digital Field Application is specified as a product in its own right (section 14), not as a delta on BRAC IT's existing app. Reuse of existing code is an implementation choice                                                                                                                                                                                                                                                        |
| Depth: development-ready                  | Functional requirements, acceptance criteria, data model, state machines, API and event catalogue, NFRs                                                                                                                                                                                                                                                                                                                                    |
| Open values                               | Proposed defaults are given and flagged; none is left blank                                                                                                                                                                                                                                                                                                                                                                                |
| Delivery plan                             | Not included: no release phasing and no effort estimates                                                                                                                                                                                                                                                                                                                                                                                   |
| Modules                                   | AML/FIU and sector impact reporting fully specified. Loan insurance specified as an optional module pending BRD confirmation. Borrower self-service digital lending is out of scope, with extension points kept                                                                                                                                                                                                                            |

### 1.4 Changes from version 0.9

Everything not listed here is carried over from version 0.9 without
change. Requirement IDs are kept; requirements replaced in section 19
keep their IDs with new text, and new simulator requirements use the SIM
area.

| Where                                          | Version 0.9                                                                   | This edition                                                                                                                                                         |
|------------------------------------------------|-------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1, 2.2, 2.3, 2.4                               | Live integrations in scope                                                    | Live connections out of scope for this edition with the extension point kept; new design principle 9; simulator area SIM added                                       |
| 3.1                                            | 17 actors                                                                     | Simulator operator added (non-production environments only)                                                                                                          |
| Section 19                                     | Register of real counterparties; sandbox contract tests                       | Provider Simulator Suite: hub rules, simulator requirements, simulator register, default scenario triggers, simulator API, interim formats, acceptance, path to live |
| FR-PLT-040, onboarding stage 2                 | Paid provider calls; provider credentials and sender ID registered by the MFI | Simulated calls priced from a tariff table; simulator accounts, credentials and sender ID generated at onboarding                                                    |
| FR-MEM-003, FR-ORG-011, FR-ORG-051, FR-COL-011 | NIDA, bureaux, mobile money and bank checks                                   | Same behaviour, served by SIM-NIDA, SIM-CRB-A/B, SIM-MM and SIM-BANK                                                                                                 |
| FR-FIN-020                                     | Statements from banks and operators                                           | Statements generated by simulators from their own independent ledgers                                                                                                |
| FR-CMP-014, 020–023, 050, 053                  | BoT portal, bureau files and disputes, sanctions lists, goAML                 | SIM-BOT, SIM-CRB-A/B, SIM-LIST and SIM-FIU, using interim formats until official ones arrive                                                                         |
| FR-SHR-022, 043, 050, 052, 062, 13.9, 101, 102 | External breached-password service, aggregators, insurers                     | Offline password list; SIM-SMS; SIM-INS; per-profile finality rules                                                                                                  |
| 18.2, 21.1, 21.2, 21.5                         | 15 services; provider sandboxes in UAT                                        | provider-sim service and endpoints; Demo environment; UAT runs on simulators                                                                                         |
| NFR-PERF-003                                   | Measured to aggregator                                                        | Measured to acceptance by SIM-SMS                                                                                                                                    |
| 24                                             | Integration tests with provider simulators; go-live proof on live providers   | Simulator test level; build acceptance on simulators; first live transaction gated by 19.8                                                                           |
| 25                                             | 24 open items; provider items block go-live                                   | OI-11, 12, 14, 15, 18 block only the switch to live; OI-25 and OI-26 added; assumptions updated                                                                      |
| 26.1                                           | —                                                                             | Port, provider profile, provider_mode, scenario rule and simulator defined                                                                                           |

## 2. Product overview and scope

SMSS is one multi-tenant lending platform for Tier 2 non-deposit-taking
microfinance providers in Tanzania. Each MFI stays an independent
licensed lender with its own customers, products, books and regulatory
filings. The platform provides the shared work every MFI needs: sign-in,
approvals, payments, SMS, offline field work, accounting, audit and
regulatory reporting. The BoT register lists 3,252 operating Tier 2
providers across 26 regions (14 August 2026), and the National
Microfinance Policy 2017 names weak MIS, poor record keeping and the
lack of a central loan register as sector barriers.

### 2.1 Tier 2 provider types SMSS must serve

GN 679 reg. 3 defines Tier 2 as credit companies, financial
organisations, housing microfinance companies, individual money lenders
and digital microfinance lenders. SMSS shall model the provider type on
the MFI record because rules differ by type:

| Provider type                | Rule differences the system must enforce                                                                                                                                                                              |
|------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Credit company               | Board required (reg. 17); full rule set                                                                                                                                                                               |
| Financial organisation       | Board or governing body required; full rule set                                                                                                                                                                       |
| Housing microfinance company | Housing loan classification and provisioning schedule (reg. 45(3)–(4))                                                                                                                                                |
| Individual money lender      | No board (reg. 17(1)); cannot hold cash collateral, guarantees or compulsory savings (reg. 23(3)); must incorporate once portfolio exceeds TZS 200 million or borrowers exceed 100 (reg. 59), so SMSS raises an alert |
| Digital microfinance lender  | May onboard on SMSS for back office; borrower self-service channel is out of scope (2.3)                                                                                                                              |

### 2.2 In scope

- Multi-MFI platform: tenant isolation at three levels, MFI onboarding,
  data migration, opening-balance certification, exit export.

- Institution & Branch: licence, branches, centres, users, roles, branch
  day, BoT-approved changes.

- Member & Product: individual and group members, NIDA e-KYC (served by
  the identity simulator in this edition), consent, groups and centres,
  loan products and fees.

- Origination & Approval: application, appraisal, credit bureau enquiry
  (simulated bureaux), approval limits, refusal, key facts statement,
  guarantor disclosure, agreement, payout.

- Loan Servicing & Collateral: activation, schedules, accrual,
  allocation, rescheduling, restructuring, arrears, classification,
  write-off, statements, closure, collateral register, cash collateral
  and compulsory savings as liabilities.

- Collections & Field Operations: due lists, centre meetings, DFA
  receipts, mobile money and bank collections (simulated operators and
  banks), cash custody and hand-over, follow-up, formal recovery.

- Finance & Accounting: chart of accounts, posting rules, subledger,
  general ledger, cash/bank/wallet accounts, suspense, daily
  reconciliation, provisioning, capital and liquidity monitoring, period
  close.

- Compliance & Reporting: regulatory profiles, BoT returns and monthly
  CRB file (submitted to simulated regulator and bureau inboxes),
  complaints, conduct monitoring, AML/FIU, governance submissions,
  management and sector reporting.

- Digital Field Application (Android, offline-first) and the branch web
  workspace.

- Borrower notifications by SMS in Kiswahili or English, delivered
  through the simulated SMS gateway.

- Optional module: loan insurance administration (credit-life) through
  insurers (a simulated insurer in this edition), where the MFI acts as
  agent (reg. 21(g)).

- Provider Simulator Suite (section 19): in-house simulators for every
  outside organisation, with scenario controls for every exception
  route, independent ledgers and statements, and a console to play the
  outside world.

### 2.3 Out of scope

| Item                                                                                                                                                             | Reason                                                                                                        | Extension point kept                                                                                  |
|------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------|
| Public deposits and voluntary savings                                                                                                                            | Prohibited by reg. 22(a)                                                                                      | Product engine refuses savings products unless a BoT authorisation reference is verified (BR-MEM-001) |
| Borrower self-service digital lending (app or USSD loan applications)                                                                                            | Not selected for this specification                                                                           | Origination API accepts a channel value; a future channel can submit applications through it          |
| HR, payroll, procurement, fixed-asset registers                                                                                                                  | Outside the core (WP2 §1)                                                                                     | GL accepts journal imports from external systems through the journal API                              |
| Tier 1, Tier 3 (SACCOS), Tier 4 (community groups)                                                                                                               | Market decision: Tier 2                                                                                       | Regulatory profile model (section 12) can hold other profiles                                         |
| Tax filing with TRA, NSSF returns                                                                                                                                | Filed by the MFI through TRA and NSSF channels                                                                | GL extracts and withholding-tax ledgers are exportable                                                |
| Live connections to NIDA, credit bureaux, mobile money operators, banks and TIPS, SMS aggregators, email relay, BoT, FIU, insurers and sanctions-list publishers | Build and prove the core business domain without waiting for provider agreements, specifications or sandboxes | One port per capability (INT-001); a live adapter is one new class plus configuration (19.8)          |
| Provider onboarding: contracts, certification, IP allow-listing, TCRA sender-ID registration, nightly sandbox contract tests                                     | Depends on the live connections above                                                                         | Steps listed in 19.8                                                                                  |

### 2.4 Design principles (binding)

1.  **One owner per record.** Each record belongs to one domain service.
    Other services receive its events and never write to it. Loan
    Servicing holds the one authoritative loan account.

2.  **Each MFI is a separate workspace.** Every row carries mfi_id. A
    request without a tenant context returns nothing. Shared technology,
    never shared accountability.

3.  **Rules are controls.** Regulatory values are dated, versioned
    parameters by jurisdiction, enforced in the domain that owns the
    decision. Each MFI's board remains accountable to BoT.

4.  **Money is settled by evidence.** One internal transaction ID per
    payout links every provider attempt. An unknown outcome is never
    resubmitted blindly. A payout is made only on the provider's
    authoritative evidence of credit to the borrower. Every receipt is
    counted once. Every confirmed money event produces balanced,
    traceable entries. Every account is reconciled daily.

5.  **The DFA is a channel, not a domain.** It captures and syncs; the
    owning domain validates and records.

6.  **Nothing is lost or applied twice.** Every cross-service hand-over
    carries an idempotency key. Failures go to an exception queue with
    an owner and an ageing clock.

7.  **Three dates are kept apart.** Value date (when the money moved),
    posting date (when it was recorded) and accounting period (where it
    lands in the books).

8.  **Corrections are new records.** Financial records are never updated
    in place or deleted; they are reversed and replaced under
    maker-checker.

9.  Simulated outside world, real inside rules. In this edition every
    outside party is a simulator, but nothing inside SMSS is simplified
    for it: payouts still wait for evidence, unknown outcomes are still
    never resent, receipts still reconcile against an independent
    statement, and notice clocks still wait for delivery reports.

## 3. Users, roles and permissions

Every user belongs to exactly one MFI, or to the SSE platform team, and
is scoped further to region, branch or own portfolio. Borrowers and
guarantors do not log in; they are served by staff and receive SMS.
Roles are templates the MFI can copy and narrow, never widen beyond the
platform maximum.

### 3.1 Actors

| Actor                              | Belongs to             | Channel                 | Notes                                                                                                                                                             |
|------------------------------------|------------------------|-------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Borrower (member)                  | MFI                    | None (SMS only)         | Individual or group member; receives receipts, reminders, statements, notices                                                                                     |
| Guarantor                          | MFI                    | None (SMS, paper)       | Receives written liability disclosure (reg. 55)                                                                                                                   |
| Field / loan officer               | MFI branch             | DFA, web                | Owns a portfolio of centres and members                                                                                                                           |
| Branch manager                     | MFI branch             | Web, DFA                | Branch day, approvals within limit, supervisor of officers                                                                                                        |
| Branch accountant / cashier        | MFI branch             | Web                     | Cash and vault, hand-over receipt, bank deposits                                                                                                                  |
| Credit approver (committee member) | MFI                    | Web                     | Approves above branch limits; MFA mandatory                                                                                                                       |
| Finance lead                       | MFI head office        | Web                     | GL, reconciliations, posting exceptions, period close, opening balance certificate                                                                                |
| Compliance officer                 | MFI head office        | Web                     | Returns, CRB file, complaints, conduct monitoring                                                                                                                 |
| AML designated officer (MLRO)      | MFI head office        | Web                     | AML alerts, cases, STR filing to FIU                                                                                                                              |
| Internal auditor                   | MFI                    | Web, read-only          | Reg. 27 duties; read access to all MFI data and audit trail                                                                                                       |
| MFI administrator                  | MFI head office        | Web                     | Users, roles, branches, products, parameters within platform limits                                                                                               |
| CEO / board viewer                 | MFI                    | Web, read-only          | Dashboards, board packs, return approvals where delegated                                                                                                         |
| External auditor                   | MFI (time-boxed guest) | Web, read-only          | Granted by MFI admin for an engagement window                                                                                                                     |
| SSE platform operator              | SSE                    | Admin console           | Onboarding, tenancy placement, platform parameters; no MFI business data                                                                                          |
| SSE support engineer               | SSE                    | Admin console           | Sees MFI data only with that MFI's time-limited approval; every access logged                                                                                     |
| SSE / TAMFI / TAMIU / FSDT analyst | SSE                    | Sector portal           | Aggregated, anonymised sector data only                                                                                                                           |
| BoT examiner                       | External               | Export pack, guest view | Read-only, time-boxed access or evidence export on the MFI's instruction (Cloud para. 12(d))                                                                      |
| Simulator operator (test and demo) | SSE platform team      | Simulator console       | Plays the outside world in Dev, Test, UAT and Demo: triggers payments, sets scenarios, decides claims; never sees MFI business screens; role absent in production |

### 3.2 Permission matrix (default role templates)

Key: **C** create/capture, **A** approve (checker), **R** read, **—**
none. Scope in brackets: (P) own portfolio, (B) branch, (R) region, (M)
whole MFI.

| Capability                     | Field officer | Branch manager       | Accountant | Credit approver    | Finance lead      | Compliance | MLRO    | MFI admin                | Int. auditor |
|--------------------------------|---------------|----------------------|------------|--------------------|-------------------|------------|---------|--------------------------|--------------|
| Register member / group        | C (P)         | A (B)                | —          | R                  | —                 | R          | R       | —                        | R (M)        |
| Loan application               | C (P)         | C/A within limit (B) | —          | A within limit (M) | —                 | R          | R       | —                        | R (M)        |
| Payout instruction             | —             | C (B)                | C (B)      | A (M)              | A (M)             | —          | —       | —                        | R (M)        |
| Field receipt                  | C (P)         | C (B)                | C (B)      | —                  | R                 | —          | R       | —                        | R (M)        |
| Cash hand-over                 | C (P)         | A (B)                | A (B)      | —                  | R                 | —          | —       | —                        | R (M)        |
| Branch day open/close          | —             | C (B)                | C (B)      | —                  | A provisional (M) | —          | —       | —                        | R (M)        |
| Reschedule / restructure       | C request (P) | C (B)                | —          | A (M)              | R                 | R          | —       | —                        | R (M)        |
| Write-off                      | —             | C (B)                | —          | A per limit (M)    | A (M)             | R          | —       | —                        | R (M)        |
| Manual journal                 | —             | —                    | C (B)      | —                  | A (M)             | —          | —       | —                        | R (M)        |
| Period close                   | —             | —                    | —          | —                  | C/A (M)           | R          | —       | —                        | R (M)        |
| Regulatory return              | —             | —                    | —          | —                  | C (M)             | C (M)      | —       | —                        | R (M)        |
| Return approval for submission | —             | —                    | —          | —                  | —                 | A (M)      | —       | —                        | R (M)        |
| Complaint                      | C (P)         | C/A (B)              | —          | —                  | —                 | C/A (M)    | —       | —                        | R (M)        |
| AML case / STR                 | —             | —                    | —          | —                  | —                 | R          | C/A (M) | —                        | R (M)        |
| Product and fee setup          | —             | —                    | —          | —                  | R                 | R          | —       | C (M), A by second admin | R (M)        |
| Users and roles                | —             | —                    | —          | —                  | —                 | —          | —       | C (M), A by second admin | R (M)        |

### 3.3 Access control requirements

- **FR-SHR-001** Segregation of duties: the system shall prevent the
  same user acting as maker and checker on one item, including via a
  second account linked to the same national ID.

- **FR-SHR-002** Approval limits shall be set per role and per product
  as an amount band. An approval above a user's limit routes to the next
  level automatically.

- **FR-SHR-003** Approvers, finance leads, MFI admins, MLROs and all SSE
  users shall sign in with MFA. Field officers sign in to the DFA with
  device binding plus PIN or biometric (section 14).

- **FR-SHR-004** Data scope (portfolio, branch, region, MFI) shall be
  enforced in the service layer and again by database row-level
  security, never by the user interface alone.

- **FR-SHR-005** Support access by SSE staff shall require a request
  naming the MFI, reason and duration (maximum 72 hours
  **\[Default\]**), approved by that MFI's admin. Access ends
  automatically; every query and screen view is logged.

- **FR-SHR-006** Loans to an MFI's own officers and employees shall be
  flagged by linking the member record to a staff record, and shall
  follow the lending-policy terms for staff loans (reg. 37(2)(i)), with
  the staff member barred from any step on their own loan.

Acceptance (FR-SHR-001): Given loan L prepared by user U, when U opens
the approval task for L, then the approve action is not offered and a
direct API call returns 403 with code SOD_VIOLATION.

## 4. Regulatory baseline and rule engine parameters

All regulatory values below are data in the rule engine, keyed by
jurisdiction (TZ-MAINLAND, TZ-ZANZIBAR), provider_type and
effective_from. No service hard-codes them. Changing a value creates a
new version; past decisions keep the version they were made under.
Tanzanian counsel signs off the Mainland rule set before go-live
(OI-01); the Zanzibar profile is loaded from the Zanzibar Tier 2
Regulations 2025 after counsel review (OI-02).

### 4.2 Mainland Tier 2 rule set (baseline)

| Rule ID    | Rule                                           | Value (TZ-MAINLAND)                                                                                                                                                                                                                       | Source                               | Enforced by                      |
|------------|------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------|----------------------------------|
| BR-MEM-001 | No public deposits or voluntary savings        | Savings product types blocked unless BoT authorisation ref verified                                                                                                                                                                       | reg. 22(a)                           | Member & Product                 |
| BR-MEM-002 | Interest method                                | Reducing balance only; flat rate not configurable unless counsel records an exception                                                                                                                                                     | FCP reg. 11(4) as amended; LC-03     | Member & Product, Loan Servicing |
| BR-MEM-003 | New or increased fees                          | Need a BoT approval reference before activation; banned fee types not selectable                                                                                                                                                          | FCP reg. 25(3); Fees Guidelines 2024 | Member & Product                 |
| BR-MEM-004 | Fee change go-live                             | Within 30 days of publication after BoT approval, unless BoT says otherwise                                                                                                                                                               | FCP reg. 25(6)                       | Member & Product                 |
| BR-MEM-005 | No rate change on existing balances            | Rate or penalty changes apply to new loans only                                                                                                                                                                                           | FCP reg. 11(2)(c)                    | Loan Servicing                   |
| BR-MEM-006 | Promotional use of data                        | Separate opt-in consent before marketing SMS                                                                                                                                                                                              | FCP reg. 39(c)                       | Notifications                    |
| BR-ORG-001 | Credit-information consent                     | Written consent on the application before any CRB enquiry; image of signed consent kept                                                                                                                                                   | reg. 36, 38(2); CRB reg. 24          | Origination                      |
| BR-ORG-002 | Minimum application fields                     | 15 fields of reg. 38(1)(a)–(n) mandatory                                                                                                                                                                                                  | reg. 38(1)                           | Origination                      |
| BR-ORG-003 | Agreement contents                             | 12 elements of reg. 39(2)(a)–(l) must be present before signing                                                                                                                                                                           | reg. 39(2)                           | Origination                      |
| BR-ORG-004 | Key facts statement                            | Signed before agreement; attached to it                                                                                                                                                                                                   | FCP reg. 27                          | Origination                      |
| BR-ORG-005 | Agreement language                             | English or Kiswahili per borrower choice; choice stored                                                                                                                                                                                   | FCP reg. 15(3)                       | Origination                      |
| BR-ORG-006 | Refusal notice                                 | Coded reason communicated within 7 calendar days                                                                                                                                                                                          | reg. 40                              | Origination                      |
| BR-ORG-007 | Guarantor disclosure                           | Written statement with MFI name and address, loan number, borrower, amount, grant date, guarantor signature                                                                                                                               | reg. 55                              | Origination                      |
| BR-LSV-001 | Value-dated credit                             | Payment credited on the date it was made                                                                                                                                                                                                  | reg. 42(1)                           | Loan Servicing                   |
| BR-LSV-002 | Allocation order                               | Due interest, then fees and charges, then principal                                                                                                                                                                                       | reg. 42(2)                           | Loan Servicing                   |
| BR-LSV-003 | Early repayment                                | Allowed any time, no notice, no penalty; no interest for remaining term                                                                                                                                                                   | reg. 42(3)–(4); LC-02                | Loan Servicing                   |
| BR-LSV-004 | Past due                                       | Whole loan past due when any instalment unpaid 1 day or more; group loan when a member's default is uncovered                                                                                                                             | reg. 44                              | Loan Servicing                   |
| BR-LSV-005 | Interest-only miss                             | Missed interest puts entire balance in arrears                                                                                                                                                                                            | reg. 45(5)                           | Loan Servicing                   |
| BR-LSV-006 | Classification (general)                       | 0–5 Current; 6–30 Especially Mentioned; 31–60 Substandard; 61–90 Doubtful; over 90 Loss                                                                                                                                                   | reg. 45(1)                           | Loan Servicing                   |
| BR-LSV-007 | Provision rates (general)                      | 1%, 5%, 25%, 50%, 100%                                                                                                                                                                                                                    | reg. 45(2)                           | Finance                          |
| BR-LSV-008 | Housing classification                         | 91–180 Substandard; 181–360 Doubtful; 361+ Loss; 0–90 treated per OI-03                                                                                                                                                                   | reg. 45(3)–(4); LC-01                | Loan Servicing                   |
| BR-LSV-009 | Restructuring and write-off                    | Only per lending-policy criteria and approval levels, maker-checker                                                                                                                                                                       | reg. 37(2)(n),(p), 43                | Loan Servicing                   |
| BR-LSV-010 | Cash collateral, guarantee, compulsory savings | Separate bank account; never lent; refunded on fulfilment; not allowed for individual money lenders                                                                                                                                       | reg. 23                              | Loan Servicing, Finance          |
| BR-LSV-011 | Statements                                     | Free statement at least monthly; closing statement; balance on request (complaint SLA 48 h for statement requests)                                                                                                                        | FCP reg. 28; FCP Sch. 1              | Loan Servicing                   |
| BR-LSV-012 | Settlement declaration                         | Written, with required contents, signed by authorised representative                                                                                                                                                                      | FCP reg. 29(2)                       | Loan Servicing                   |
| BR-LSV-013 | Collateral release                             | Within 30 days of full settlement                                                                                                                                                                                                         | FCP reg. 29(3)                       | Loan Servicing                   |
| BR-LSV-014 | Collateral disposal                            | Mortgaged property: 60 days after written demand; other: notice per agreement; independent valuation (forced sale and market value); not below forced sale value in first two auctions; proceeds to loan, then costs, balance to borrower | reg. 41                              | Loan Servicing, Collections      |
| BR-COL-001 | Notice before recovery                         | 14 days' written notice before debt collection or recovery starts                                                                                                                                                                         | reg. 56(2)(a); LC-05                 | Collections                      |
| BR-COL-002 | Charges in recovery                            | Only interest, fees and charges stated in the agreement                                                                                                                                                                                   | reg. 56(3)                           | Collections                      |
| BR-COL-003 | External debt collectors                       | Licensed collectors only; licence number recorded                                                                                                                                                                                         | reg. 56(4)                           | Collections                      |
| BR-FIN-001 | Financial year                                 | 1 January to 31 December                                                                                                                                                                                                                  | reg. 24(3)                           | Finance                          |
| BR-FIN-002 | Minimum capital                                | TZS 20,000,000 or higher amount set by BoT for that MFI                                                                                                                                                                                   | reg. 46(1)–(2)                       | Finance                          |
| BR-FIN-003 | Capital restoration plan                       | Due within 30 days of shortfall                                                                                                                                                                                                           | reg. 46(5)                           | Compliance                       |
| BR-FIN-004 | Minimum liquid assets                          | 5% of total assets; eligible assets per reg. 47(2)                                                                                                                                                                                        | reg. 47                              | Finance                          |
| BR-FIN-005 | Dividend block                                 | No distribution that breaches minimum capital                                                                                                                                                                                             | reg. 49(2)                           | Finance                          |
| BR-CMP-001 | CRB submission                                 | Monthly, all existing and new facilities                                                                                                                                                                                                  | reg. 35(2)                           | Compliance                       |
| BR-CMP-002 | CRB dispute                                    | Investigation by data provider within 15 working days                                                                                                                                                                                     | CRB reg. 25(3)                       | Compliance                       |
| BR-CMP-003 | Audited accounts                               | Within 4 months of 31 December                                                                                                                                                                                                            | reg. 25                              | Compliance                       |
| BR-CMP-004 | Periodic BoT returns                           | Format and frequency set by BoT (template-driven)                                                                                                                                                                                         | reg. 50; OI-04                       | Compliance                       |
| BR-CMP-005 | Complaint resolution, credit facilities        | 14 days; final decision in writing; escalation route to BoT stated                                                                                                                                                                        | FCP reg. 46, 48, 49 and Sch. 1       | Compliance                       |
| BR-CMP-006 | BoT-directed complaint response                | Response to BoT within 10 days (extension up to half)                                                                                                                                                                                     | FCP reg. 52(2)–(3)                   | Compliance                       |
| BR-CMP-007 | Price publication                              | Rates and fees published quarterly within 5 working days                                                                                                                                                                                  | FCP reg. 40(3)(a)                    | Compliance                       |
| BR-INS-001 | Branch open, relocate, close                   | Prior BoT approval reference required                                                                                                                                                                                                     | reg. 9(2)                            | Institution                      |
| BR-INS-002 | Lending policy review                          | At least every 3 years; changes need BoT approval reference                                                                                                                                                                               | reg. 37(3); 2026 guidance note       | Institution                      |
| BR-INS-003 | Non-Tanzanian staff                            | Prior BoT approval; maximum 5 unless authorised                                                                                                                                                                                           | reg. 20                              | Institution                      |
| BR-INS-004 | Sole proprietor threshold                      | Alert when portfolio over TZS 200 million or borrowers over 100                                                                                                                                                                           | reg. 59                              | Institution                      |
| BR-INS-005 | External auditor                               | Rotation at most 3 consecutive years; vacancy at most 90 days; change mid-audit needs BoT approval                                                                                                                                        | reg. 29, 33, 34                      | Institution                      |

The Zanzibar profile copies this structure. Any value counsel cannot
confirm is loaded with the Mainland value and a pending_confirmation
flag that shows on every screen where it applies.

### 5.2 Tenancy levels

| Level                | Storage                                                               | Isolation                            | Placement rule **\[Default\]** (OI-05)              | Backup and restore                                   |
|----------------------|-----------------------------------------------------------------------|--------------------------------------|-----------------------------------------------------|------------------------------------------------------|
| 1 Pooled             | Shared database, one schema per service, shared tables                | mfi_id on every row + PostgreSQL RLS | Up to 5,000 active loans and up to 10 branches      | Cluster backup; single-MFI logical restore by mfi_id |
| 2 Dedicated schema   | Own schema per service on a shared cluster (max 200 MFIs per cluster) | Own schema + RLS kept on             | 5,001–50,000 active loans, or more than 10 branches | Schema-level backup and restore                      |
| 3 Dedicated database | Own database, one schema per service                                  | Own database + RLS kept on           | Over 50,000 active loans, or contract requires it   | Own backups, point-in-time restore                   |

- **FR-PLT-010** The same service code shall serve all three levels. The
  tenant context resolver reads mfi_id from the token, looks up the
  directory (cached, 60-second TTL, invalidated on change) and opens a
  connection with SET app.mfi_id before any query.

- **FR-PLT-011** Every table holding MFI data shall have mfi_id NOT
  NULL, an RLS policy mfi_id = current_setting('app.mfi_id')::uuid, and
  FORCE ROW LEVEL SECURITY. Database roles used by services shall not
  have BYPASSRLS.

- **FR-PLT-012** A query run without a tenant context shall return zero
  rows, not an error that leaks schema names.

- **FR-PLT-013** Moving an MFI between levels shall be an SSE workflow:
  freeze writes after branch-day close, copy, verify row counts and
  control totals per table, switch the directory, unfreeze. Target
  downtime under 2 hours **\[Default\]**, scheduled outside 06:00–22:00
  EAT.

- **FR-PLT-014** Platform-wide reference data (regions, districts,
  banks, mobile money operators, ISIC economic sectors, currency,
  holiday calendar, rule engine) lives in a platform schema readable by
  all tenants and writable only by SSE.

- **FR-PLT-015** Cross-MFI access tests (section 24) shall run in CI on
  every release; a single failure blocks the release.

## 13. Shared platform services

Shared services serve every MFI and never hold an MFI's decisions. Each
is used in one of three ways (Solution Architecture slide 3): a
synchronous **call**, a Temporal **workflow**, or an **event** reaction
after the fact.

## 16. State machines

Every state change below is a command on the owning service, validated
against this table, stored with actor and reason, and published through
the outbox. A transition not listed is refused with INVALID_TRANSITION.

## 17. Data model

Each service owns one PostgreSQL schema; no service reads another's
tables. Cross-service references are IDs only, kept consistent by
events. This section lists the core entities and their key columns; the
full DDL is generated from Flyway migrations, which are the source of
truth once development starts.

### 17.1 Conventions (every table)

| Column                          | Type                                                                               | Rule                                           |
|---------------------------------|------------------------------------------------------------------------------------|------------------------------------------------|
| id                              | uuid (v7)                                                                          | Primary key, time-ordered                      |
| mfi_id                          | uuid NOT NULL                                                                      | RLS key; first column of every composite index |
| branch_id                       | uuid                                                                               | On all operational records                     |
| created_at, created_by          | timestamptz, uuid                                                                  | Set by the service, never the client           |
| updated_at, updated_by, version | timestamptz, uuid, int                                                             | Optimistic locking on mutable entities         |
| Money                           | numeric(18,2)                                                                      | TZS; never float                               |
| Dates                           | date for value and due dates; timestamptz (UTC) for events; display in EAT (UTC+3) |                                                |
| Status                          | text with CHECK constraint                                                         | Values from section 16                         |
| Soft delete                     | Not used for financial records                                                     | Reversal instead                               |

Every service schema also has outbox (id, mfi_id, aggregate_type,
aggregate_id, event_type, event_version, payload jsonb, occurred_at,
idempotency_key) and inbox (consumer, event_id, processed_at) for
idempotent consumption.

## 18. API and event catalogue

Services talk by REST over Istio mTLS for calls, by Temporal for
workflows, and by outbox events delivered by the Debezium relay. Every
API is contract-first in OpenAPI 3.1; every event has a JSON Schema in a
shared registry repository. Contracts are reviewed before code.

### 18.1 API conventions

- Base path /api/\<service\>/v1/...; breaking changes create /v2 and
  both run for at least 6 months.

- Tenant comes from the token only. A mfi_id in a path or body is
  ignored for authorisation and must match the token if present.

- Every POST or PATCH that changes state requires an Idempotency-Key
  header (UUID). The service stores key + request hash + response for 7
  days; a replay returns the stored response; same key with a different
  body returns 409 IDEMPOTENCY_CONFLICT.

- Errors are RFC 9457 application/problem+json with a stable code (for
  example SOD_VIOLATION, RULE_BLOCKED, INVALID_TRANSITION,
  PERIOD_CLOSED), a message in the caller's language, and the rule key
  when a rule blocked the request.

- Lists use cursor pagination (?limit=50&cursor=..., max 500) and
  explicit filters; no unbounded queries.

- Money as strings with two decimals ("184600.00"), dates ISO-8601,
  timestamps UTC with offset.

- Optimistic concurrency with If-Match: \<version\> on updates.

- Rate limits at APISIX per user and per MFI; 429 with Retry-After.

### 18.3 Event envelope

{  
"event_id": "0193f1c2-...",  
"event_type": "loan.RepaymentAllocated",  
"event_version": 1,  
"mfi_id": "0192ab...",  
"source": "loan-servicing",  
"aggregate_id": "loan-uuid",  
"aggregate_seq": 42,  
"occurred_at": "2026-12-04T07:15:00Z",  
"value_date": "2026-12-03",  
"correlation_id": "ptx or request id",  
"payload": { }  
}

Consumers process in aggregate_seq order per aggregate. An event that
arrives out of order waits up to 5 minutes for the gap **\[Default\]**,
then goes to the exception queue (OI-17). Consumers record event_id in
their inbox before acting, so a redelivered event is a no-op.

### 18.4 Event catalogue

| Event                                                      | Producer             | Consumers                                                | Key payload                            |
|------------------------------------------------------------|----------------------|----------------------------------------------------------|----------------------------------------|
| institution.BranchDayOpened / Closed / ProvisionallyClosed | institution-iam      | finance, collections                                     | branch, date, exceptions               |
| customer.MemberReady                                       | customer-origination | collections, aml, audit                                  | member, kyc ref                        |
| customer.ProductVersionApproved                            | customer-origination | loan-servicing, finance, dfa-sync                        | product version                        |
| origination.ApplicationRefused                             | customer-origination | notifications, compliance                                | reason code, notice due                |
| origination.LoanApproved                                   | customer-origination | payment-tracker, audit                                   | terms                                  |
| origination.PayoutConfirmed                                | customer-origination | loan-servicing                                           | ptx_id, value date, evidence           |
| loan.LoanActivated                                         | loan-servicing       | finance, collections, notifications, compliance          | principal, fees deducted, schedule ref |
| loan.InterestAccrued                                       | loan-servicing       | finance                                                  | branch, date, totals, loan detail ref  |
| loan.FeeCharged                                            | loan-servicing       | finance, notifications                                   | fee type, amount                       |
| loan.RepaymentAllocated                                    | loan-servicing       | finance, compliance, notifications, aml                  | split, value date, balances            |
| loan.RepaymentReversed                                     | loan-servicing       | finance, notifications                                   | original event                         |
| loan.InstalmentOverdue                                     | loan-servicing       | collections, compliance                                  | DPD, amount overdue                    |
| loan.ArrearsCleared                                        | loan-servicing       | collections                                              |                                        |
| loan.LoanRestructured                                      | loan-servicing       | finance, compliance, collections                         | new schedule version                   |
| loan.LoanClassifiedMonthEnd                                | loan-servicing       | finance, compliance                                      | class, outstanding                     |
| loan.LoanWrittenOff                                        | loan-servicing       | finance, compliance, collections                         | amounts                                |
| loan.LoanClosed                                            | loan-servicing       | finance, customer-origination, compliance, notifications | outcome                                |
| loan.CollateralReleaseDue                                  | loan-servicing       | collections, compliance                                  | due date                               |
| collections.PaymentReceived                                | collections          | loan-servicing, aml                                      | receipt, channel, value date           |
| collections.CashHandedOver                                 | collections          | finance                                                  | officer, amount, deposit ref           |
| collections.CustodyDifference                              | collections          | finance, exceptions                                      | amount, officer                        |
| collections.RecoveryNoticeIssued                           | collections          | compliance, notifications                                | delivered on, eligible from            |
| finance.MoneyPosted                                        | finance              | compliance (reporting)                                   | journal ref                            |
| finance.PeriodClosed                                       | finance              | compliance                                               | period                                 |
| finance.CapitalBreach / LiquidityBreach                    | finance              | compliance, notifications                                | figures                                |
| compliance.ReturnReady / ReturnSubmitted / FileRejected    | compliance           | audit, notifications                                     | obligation, status                     |
| payments.AttemptStateChanged                               | payment-tracker      | customer-origination, finance                            | ptx, attempt, state                    |

## 21. Technical architecture and engineering standards

SMSS runs as Java microservices on Kubernetes in a primary data centre
in Tanzania, replicated to a warm-standby DR data centre also in
Tanzania. This section fixes the service inventory and stack from
Solution Architecture V2 and adds the engineering rules the team builds
to.

### 21.1 Service inventory

The deck names five business services and "10 platform services" but
lists more platform components than that. This specification fixes the
inventory below; the count is 5 business + 10 platform services, with
Temporal, Debezium and Keycloak counted as infrastructure. This edition
adds provider-sim as a sixteenth service; it stays in non-production
environments when live integrations arrive (19.8).

| \#  | Service                             | Kind                   | Owns (schema)                                          | WP2 domain                                     |
|-----|-------------------------------------|------------------------|--------------------------------------------------------|------------------------------------------------|
| 1   | customer-origination                | Business               | customer, origination                                  | 01 Member & Product, 02 Origination & Approval |
| 2   | loan-servicing                      | Business               | loan                                                   | 03 Loan Servicing & Collateral                 |
| 3   | collections (incl. dfa-sync module) | Business               | collections                                            | 04 Collections & Field Operations              |
| 4   | finance                             | Business               | finance                                                | 05 Finance & Accounting                        |
| 5   | compliance-reporting                | Business               | compliance                                             | 06 Compliance & Reporting                      |
| 6   | institution-iam                     | Platform               | institution, platform (MFI register, tenant directory) | Institution & Branch                           |
| 7   | rule-engine                         | Platform               | platform.rule\*                                        | Shared                                         |
| 8   | payment-tracker                     | Platform               | payments                                               | Shared                                         |
| 9   | integration-hub                     | Platform               | hub (raw messages, provider config)                    | Shared                                         |
| 10  | notifications                       | Platform               | notify                                                 | Shared                                         |
| 11  | documents                           | Platform               | docs                                                   | Shared                                         |
| 12  | audit                               | Platform               | audit                                                  | Shared                                         |
| 13  | aml                                 | Platform               | aml                                                    | Shared (cases surface in Compliance UI)        |
| 14  | exceptions-recon                    | Platform               | exceptions                                             | Shared                                         |
| 15  | sector-reports                      | Platform               | sector (anonymised)                                    | Shared                                         |
| 16  | provider-sim                        | Platform (test double) | sim (simulator state, ledgers, outboxes, rules)        | Outside world (simulated, section 19)          |
| —   | web-workspace (BFF + SPA)           | Channel                | none                                                   | Channel                                        |
| —   | cdc-relay                           | Infrastructure         | relay offsets                                          | Debezium embedded engine                       |

Data protection (FR-SHR-090–092) is a library plus a key-management
service (Vault Transit), not a separate service.

### 21.2 Technology stack

| Layer                  | Choice                                                                                                                                            | Source          |
|------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|-----------------|
| Language and framework | Java 25 LTS, Spring Boot 4, Spring Modulith inside each service                                                                                   | Deck            |
| Container platform     | Kubernetes (CNCF-conformant), Helm charts, GitOps with Argo CD                                                                                    | Deck + default  |
| Service mesh           | Istio, STRICT mTLS, authorisation policies per service                                                                                            | Deck            |
| Gateway                | Apache APISIX: TLS termination, JWT validation, rate limits, routing                                                                              | Deck            |
| Identity               | Keycloak (OIDC), Organizations per MFI                                                                                                            | Deck            |
| Workflow               | Temporal (self-hosted, PostgreSQL persistence, separate cluster)                                                                                  | Deck            |
| Events                 | Transactional outbox + Debezium embedded engine in cdc-relay, delivering to subscriber REST endpoints with idempotency keys and retries; no Kafka | Deck            |
| Database               | PostgreSQL 18, Patroni HA, streaming replication to DR, read replica for reporting, pgBackRest backups                                            | Deck + default  |
| Object storage         | S3-compatible (MinIO or equivalent) in both DCs, versioned, WORM bucket for audit roots                                                           | Default         |
| Secrets and keys       | HashiCorp Vault (KV, Transit for field encryption, PKI for mesh CA)                                                                               | Default         |
| Web front end          | React + TypeScript SPA, server-side BFF in Spring Boot; Kiswahili and English                                                                     | Default (OI-20) |
| Mobile                 | Kotlin, Jetpack Compose (section 14)                                                                                                              | Default         |
| Reporting              | SQL views + report service rendering XLSX (Apache POI), PDF (OpenPDF / PDF/A); embedded dashboards (Apache Superset) on the reporting replica     | Default         |
| Observability          | OpenTelemetry tracing, Prometheus, Grafana, Loki; trace ID on every log line and event                                                            | Default         |
| CI/CD                  | Git, trunk-based, pipeline with SAST, dependency and container scanning, SBOM                                                                     | Default         |
| External providers     | Provider Simulator Suite (provider-sim), built in-house in Java 25 and Spring Boot 4; no third-party provider SDK, sandbox or hosted mock service | This edition    |

### 21.4 Engineering standards

- Each service is a modular monolith inside (Spring Modulith modules for
  aggregates), exposing only its API and events.

- Hexagonal structure: domain code has no framework or database imports;
  adapters for persistence, REST, events, Temporal.

- Money and date logic only through smss-loan-math and a Money value
  type; static analysis forbids double and float in domain packages.

- Database access through jOOQ or Spring Data JDBC; every query runs
  inside a tenant-scoped connection (FR-PLT-010). A unit test fails any
  repository method not covered by an RLS test.

- Schema migrations with Flyway, backward-compatible (expand, migrate,
  contract), rolled out in waves across tenancy levels.

- Feature flags per MFI for optional modules and staged rollout.

- Code review mandatory; two approvals for code touching money,
  permissions or tenancy.

- Test coverage: domain modules 90% line coverage minimum, calculation
  library 100% of branches with golden vectors.

## 22. Non-functional requirements

SMSS is a mission-critical credit system under the BoT Cloud Guidelines
(para. 7(a)): it must stay in Tanzania, stay available through business
hours, and never lose a confirmed money event. Values marked
**\[Default\]** are proposals for the BRD (OI-22).

### 22.1 Capacity and performance

| ID           | Requirement                                     | Target                                                                                                                             |
|--------------|-------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------|
| NFR-CAP-001  | Sizing basis                                    | 1,000 live MFIs, 5,000 branches, 20,000 staff users, 15,000 DFA devices, 3 million members, 2 million active loans **\[Default\]** |
| NFR-CAP-002  | Concurrent web users                            | 5,000 at peak                                                                                                                      |
| NFR-CAP-003  | Receipt throughput                              | 50 receipts/s sustained, 300/s for 15 minutes (month-end, mobile money peaks)                                                      |
| NFR-PERF-001 | Web screen response                             | p95 under 1.5 s for single-record screens; lists under 2 s                                                                         |
| NFR-PERF-002 | API latency (internal call)                     | p95 under 300 ms; rule-engine evaluate p95 under 50 ms                                                                             |
| NFR-PERF-003 | Receipt to borrower SMS                         | 95% within 2 minutes of validation (measured to acceptance by SIM-SMS in this edition)                                             |
| NFR-PERF-004 | DFA sync                                        | 200-command batch processed in under 10 s server-side                                                                              |
| NFR-PERF-005 | End-of-day batch (accrual, DPD, classification) | Under 2 hours for 2 million loans, finished by 04:00 EAT                                                                           |
| NFR-PERF-006 | Month-end close compute (one MFI, 50,000 loans) | Under 30 minutes                                                                                                                   |
| NFR-PERF-007 | Monthly CRB file (one MFI, 50,000 facilities)   | Under 15 minutes                                                                                                                   |

### 22.3 Security

| ID          | Requirement                                                                                                                                                                                  |
|-------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| NFR-SEC-001 | Data residency: all production data, backups, logs and object storage in Tanzania (Cloud para. 7(a)); no external SaaS processes personal data                                               |
| NFR-SEC-002 | Encryption in transit: TLS 1.2+ (1.3 preferred) at the edge; Istio mTLS internally; DFA certificate pinning                                                                                  |
| NFR-SEC-003 | Encryption at rest: disk/volume encryption; field-level encryption for identifiers (FR-SHR-090); per-MFI keys for documents                                                                  |
| NFR-SEC-004 | MFA for privileged roles (FR-SHR-003); privileged infrastructure access through a bastion with session recording                                                                             |
| NFR-SEC-005 | Vulnerability management: SAST and dependency scan on every build; DAST weekly; external penetration test before go-live and annually; critical findings fixed within 7 days, high within 30 |
| NFR-SEC-006 | Security baseline aligned to ISO/IEC 27001 controls (BRAC IT is certified); CIS benchmarks for Kubernetes and PostgreSQL                                                                     |
| NFR-SEC-007 | Logging: security events to a SIEM in Tanzania; retention 1 year online, 7 years archived **\[Default\]**                                                                                    |
| NFR-SEC-008 | Tenant isolation: cross-MFI tests on every release (FR-PLT-015); quarterly isolation review including reports, backups, logs, exports, support access and integrations (WP2 §10)             |
| NFR-SEC-009 | Regulator access: BoT can obtain records, audit reports and security review results on request (Cloud para. 12(d)–(f)); the platform produces an evidence export per MFI                     |
| NFR-SEC-010 | No vendor lock-in: open-source stack, open export formats, documented migration path (Cloud para. 9(e)(x))                                                                                   |

### 22.4 Data retention

- **NFR-RET-001** Retention classes: loan and customer records, 10 years
  after the relationship ends **\[Default\]**; accounting records and
  journals, 10 years after the financial year; AML records per the AML
  Act; audit log, 10 years; DFA device logs, 2 years. Final values
  confirmed by counsel (OI-06).

- **NFR-RET-002** Deletion or anonymisation at end of retention runs as
  a reviewed batch with a destruction certificate per MFI.

### 22.5 Usability, language and accessibility

- **NFR-USE-001** Full Kiswahili and English UI; borrower-facing
  documents and SMS in the borrower's chosen language.

- **NFR-USE-002** Web workspace supports current Chrome, Edge and
  Firefox; usable at 1366×768 and on 10-inch tablets; WCAG 2.2 AA for
  staff screens.

- **NFR-USE-003** Works on 1 Mbps branch links; page weight under 1 MB
  after first load.

- **NFR-USE-004** Dates shown DD/MM/YYYY; amounts with thousand
  separators and "TZS"; times in EAT.

## 24. Testing and acceptance

SMSS is accepted when every requirement's acceptance criteria pass,
every WP2 exception route has a passing end-to-end scenario, and no
cross-MFI access test fails. Tests are automated wherever possible and
run in CI; the scenario suites below are the minimum. In this edition
every outside party is a simulator, so acceptance proves the business
domain in full and the live connections are proved separately (19.8).

### 24.1 Test levels

| Level                | Scope                                                                                                                                                             | Gate                              |
|----------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|-----------------------------------|
| Unit                 | Domain logic, smss-loan-math golden vectors (TV-\*)                                                                                                               | Every commit                      |
| Contract             | OpenAPI and event schemas between services and with the DFA (consumer-driven contracts)                                                                           | Every commit                      |
| Simulator            | Scenario engine, determinism and ledger-to-statement consistency of each simulator (SIM-002 to SIM-005); port contract suites (INT-012); no-egress test (INT-005) | Every commit                      |
| Component            | One service with real PostgreSQL (Testcontainers), RLS on                                                                                                         | Every merge                       |
| Integration          | Services + Temporal + relay + provider simulators, using the scenario triggers in 19.4                                                                            | Nightly                           |
| End-to-end scenarios | 24.2 suites on a full environment                                                                                                                                 | Nightly and before release        |
| Isolation            | 24.3 cross-MFI suite                                                                                                                                              | Every release (blocking)          |
| Performance          | NFR-CAP and NFR-PERF targets on pre-production                                                                                                                    | Before go-live and each quarter   |
| Security             | SAST, DAST, penetration test                                                                                                                                      | NFR-SEC-005 cadence               |
| DR                   | Failover to DR site within RTO, data within RPO                                                                                                                   | Before go-live, then twice a year |
| UAT                  | Pilot MFIs run their own scripts on anonymised data, with simulators playing providers                                                                            | Before each MFI go-live           |

### 24.3 Cross-MFI isolation suite

For two MFIs placed at each pair of tenancy levels (1-1, 1-2, 1-3, 2-3):
every read endpoint with MFI B's IDs under MFI A's token returns 404;
every write returns 404 or 403; list endpoints never return B's rows;
reports, exports, CRB files, search, documents, audit search, DFA pull,
webhooks with B's account to A's route, and support access without
approval. Direct SQL with a service role and A's tenant setting returns
no B rows. Any failure blocks the release.

## 25. Open items, assumptions and legal questions

Twenty-six items and five legal questions remain open. None blocks the
start of development: each has a proposed default built as a
configurable parameter, so a later decision changes data, not code.
Items marked "Blocks go-live" must be closed before the first MFI
transacts. In this edition the items that depend on outside parties
(OI-11, OI-12, OI-14, OI-15, OI-18) do not block the build: simulators
and interim formats stand in for them. They block only the switch to
live (19.8).

### 25.1 Open items register

| ID    | Item                                                                                        | Proposed default or working position                                                                                 | Decision owner              | Blocks go-live           |
|-------|---------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------|-----------------------------|--------------------------|
| OI-01 | Counsel sign-off of the Mainland Tier 2 rule set incl. 2025 FCP amendments                  | Section 4.2 as written                                                                                               | Tanzanian counsel           | Yes                      |
| OI-02 | Zanzibar Tier 2 Regulations 2025 rule profile                                               | Mainland values flagged pending_confirmation                                                                         | Counsel; SSE                | Only for Zanzibar MFIs   |
| OI-03 | Housing loans 0–90 DPD and day-180 overlap (LC-01)                                          | Use general schedule for 0–90 DPD; day 180 = Substandard                                                             | Counsel                     | Yes, for housing lenders |
| OI-04 | BoT return templates, data dictionaries, frequencies, CoA mapping, 2026 guidance-note forms | Template engine built; templates loaded when received                                                                | BoT via FSDT                | Yes                      |
| OI-05 | Tenancy placement thresholds                                                                | 5,000 / 50,000 active loans; 10 branches                                                                             | SSE                         | No                       |
| OI-06 | Retention periods by record class (incl. AML Act)                                           | 10 years after relationship / financial year                                                                         | Counsel                     | Yes                      |
| OI-07 | Non-accrual policy                                                                          | Stop accrual at Loss and on write-off; cash basis after                                                              | MFI finance leads; auditors | No                       |
| OI-08 | Cure period for restructured loans                                                          | Class held until 3 consecutive on-time instalments                                                                   | BoT guidance; MFI policy    | No                       |
| OI-09 | Cash collateral in provisioning                                                             | Not deducted from provision base                                                                                     | Counsel; BoT                | No                       |
| OI-10 | Segregated collateral account in liquid assets                                              | Excluded                                                                                                             | BoT                         | No                       |
| OI-11 | BoT submission channel (portal, email, API)                                                 | Manual portal upload with recorded acknowledgement. Build uses SIM-BOT (interim format where needed)                 | BoT                         | Live switch only         |
| OI-12 | Licensed CRBs and their file and API specifications                                         | Two bureaux, monthly file + enquiry API. Build uses SIM-CRB-A/B (interim format where needed)                        | BoT; bureaux                | Live switch only         |
| OI-13 | BoT complaint categories and report format                                                  | Categories from 2025 complaints guidelines                                                                           | BoT                         | No                       |
| OI-14 | AML scope by MFI category; FIU system and format; sanctions lists                           | goAML-style XML; UN list + FIU designations. Build uses SIM-FIU, SIM-LIST (interim format where needed)              | FIU; counsel                | Live switch only         |
| OI-15 | Loan insurance scope                                                                        | Optional module per 13.9. Build uses SIM-INS (interim format where needed)                                           | FSDT, TAMFI, TAMIU          | Live switch only         |
| OI-16 | Standard EAR formula, if BoT prescribes one                                                 | IRR-based EAR per 15.6                                                                                               | BoT                         | No                       |
| OI-17 | Event ordering, stale and rejected events                                                   | Per-aggregate ordering, 5-minute gap wait                                                                            | Architecture board          | No                       |
| OI-18 | Mobile money, bank, TIPS and NIDA technical access per MFI or via SSE                       | Per-MFI credentials; SSE-arranged where cheaper. Build uses SIM-MM, SIM-BANK, SIM-NIDA (interim format where needed) | SSE; providers              | Live switch only         |
| OI-19 | Rural/urban classification source                                                           | NBS ward classification                                                                                              | SSE; FSDT                   | No                       |
| OI-20 | Web front-end stack                                                                         | React + TypeScript SPA with Spring BFF                                                                               | BRAC IT                     | No                       |
| OI-21 | Maximum Level 3 MFIs per CDC relay                                                          | 50 per relay instance                                                                                                | Architecture board          | No                       |
| OI-22 | Sizing basis for NFRs                                                                       | NFR-CAP-001 figures                                                                                                  | SSE; FSDT                   | No                       |
| OI-23 | RPO and RTO                                                                                 | 5 minutes / 4 hours                                                                                                  | SSE; MFIs; BoT              | Yes                      |
| OI-24 | BoT approval of cloud contract and policy for each MFI; SSE legal establishment             | Template contract and policy prepared by SSE                                                                         | Each MFI; SSE               | Yes                      |
| OI-25 | Interim formats for BoT returns, CRB file and STR until official specifications arrive      | SMSS interim formats (SIM-011), versioned in the repository                                                          | BRAC IT; SSE                | No                       |
| OI-26 | Who may advance simulated time, and in which environments                                   | sim_operator role in Dev, Test and Demo only (SIM-007)                                                               | SSE                         | No                       |

### 25.2 Legal questions carried from WP2

| Ref   | Question for Tanzanian counsel                                                                                                                                                                                               | Interim system behaviour                                   |
|-------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------|
| LC-01 | Provisioning of housing microfinance loans under 91 DPD, and the overlapping day-180 boundary in reg. 45(3)–(4)                                                                                                              | OI-03 default                                              |
| LC-02 | Whether an early-settlement fee is permitted, given reg. 42(3) and Guideline 15 of the 2024 fees guidelines                                                                                                                  | No early-settlement fee type exists                        |
| LC-03 | Which regulations govern Mainland Tier 2 (2026 guidance note refers to 2026 regulations); whether amended FCP, incl. reducing balance (reg. 11(4)) and monthly statements (reg. 28(1)(a)), apply to Tier 2 with no exception | Reducing balance only; monthly statements on               |
| LC-04 | Whether and when cash collateral, guarantees or compulsory savings may be applied to a defaulted or written-off loan, given reg. 23(2)                                                                                       | Application blocked; liability flagged for manual decision |
| LC-05 | When a reminder, call or visit becomes debt collection needing 14 days' notice under reg. 56                                                                                                                                 | MFI setting; default notice at first overdue               |

### 25.3 Assumptions

- The Shared Service Entity is established with authority to contract
  (WP2 §10).

- Participating MFIs remain non-deposit-taking.

- Each MFI holds its own agreements with payment providers, NIDA and
  bureaux, or the SSE arranges shared ones. Needed only for the switch
  to live (19.8), not for this edition.

- Both data centres are in Tanzania and meet the Cloud Guidelines; the
  hosting provider is selected separately.

- BoT will provide current return templates and the CRB specifications
  during the BRD stage; until then interim formats are used (SIM-011).

- Field officers have Android devices meeting 14.1, provided by the MFI
  or a programme scheme.

- Synthetic data from the simulator generators is enough to demonstrate
  every business rule; no real personal data is needed before UAT.

## 26. Glossary and traceability

### 26.1 Glossary

| Term             | Meaning                                                                                  |
|------------------|------------------------------------------------------------------------------------------|
| BoT              | Bank of Tanzania, regulator of Tier 2 providers                                          |
| CDC              | Change data capture: reading committed changes from the PostgreSQL write-ahead log       |
| CRB              | Credit reference bureau                                                                  |
| DFA              | Digital Field Application, the offline Android app for field staff                       |
| DPD              | Days past due, counted from the oldest unpaid instalment                                 |
| EAR              | Effective annual rate including all fees (reg. 39(2)(d))                                 |
| EAT              | East Africa Time, UTC+3                                                                  |
| FCP              | BoT Financial Consumer Protection Regulations 2019 as amended by GN 298 of 2025          |
| FIU              | Financial Intelligence Unit                                                              |
| GN 679           | Microfinance (Non-Deposit Taking Microfinance Service Providers) Regulations 2019        |
| KFS              | Key facts statement, signed before the loan agreement (FCP reg. 27)                      |
| Maker-checker    | Two different authorised users: one prepares, another approves                           |
| MLRO             | Money laundering reporting officer, the MFI's designated AML officer                     |
| NIDA             | National Identification Authority                                                        |
| Outbox           | Table written in the same transaction as a state change, from which events are published |
| PAR(x)           | Portfolio at risk: principal of loans over x DPD ÷ total principal                       |
| Port             | Provider-neutral interface for one external capability; adapters implement it (INT-001)  |
| Provider profile | Configured behaviour of one provider or simulator: endpoints, finality rules, tariff     |
| provider_mode    | Marker on every record produced through an adapter: SIMULATED in this edition            |
| ptx_id           | Internal payment transaction ID linking every provider attempt for one payout            |
| RLS              | PostgreSQL row-level security                                                            |
| Scenario rule    | Simulator rule that decides the outcome of a matching request (SIM-003)                  |
| Simulator        | In-house stand-in for an outside organisation, part of provider-sim (section 19)         |
| SSE              | Shared Service Entity that operates SMSS for participating MFIs                          |
| STR              | Suspicious transaction report                                                            |
| TIPS             | Tanzania Instant Payment System                                                          |
| Tier 2           | Non-deposit-taking microfinance service providers licensed under GN 679                  |
| Value date       | Date money actually moved; distinct from posting date and accounting period              |

### 26.2 Traceability: WP2 to this specification

| WP2 element                          | Specified in                                                                                                                |
|--------------------------------------|-----------------------------------------------------------------------------------------------------------------------------|
| §1 Design principles                 | 2.4                                                                                                                         |
| §2–3 Domains and capabilities        | 6 (Institution), 7 (Member & Product), 8 (Origination), 9 (Loan Servicing), 10 (Collections), 11 (Finance), 12 (Compliance) |
| §3 Customer documents and disclosure | FR-ORG-040 to 045; FR-LSV-060 to 063                                                                                        |
| §3 Compliance outputs table          | 12.2, 12.3, 20.1                                                                                                            |
| §4 Domain events                     | 18.4                                                                                                                        |
| §4 Event-to-ledger integrity         | FR-FIN-010 to 013                                                                                                           |
| §4 Borrower payment and cash custody | 10.3; FR-COL-022                                                                                                            |
| §5.1 Process A, E1–E4                | FR-MEM-004; FR-ORG-021, 022, 050–058; 24.2 suite A                                                                          |
| §5.2 Process B, E1–E6                | FR-COL-012–015, 030–044; FR-LSV-020–063; 24.2 suite B                                                                       |
| §5.3 Process C, E1–E4                | FR-FIN-012, 023, 051; FR-CMP-015; 24.2 suite C                                                                              |
| §5.4 Process D, E1–E5                | FR-INS-030–035; FR-DFA-033, 040–043; 24.2 suite D                                                                           |
| §6 Business rules                    | 4.2 (BR-\*)                                                                                                                 |
| §7 Shared services and integrations  | 13; 19                                                                                                                      |
| §8 Separation and onboarding         | 5; 23; 24.3                                                                                                                 |
| §9 Reuse and additions               | 1.3 (custom core; full DFA)                                                                                                 |
| §10 Assumptions and LC-01 to LC-05   | 25                                                                                                                          |

### 26.3 Traceability: Solution Architecture V2 to this specification

| Deck element                                                            | Specified in           |
|-------------------------------------------------------------------------|------------------------|
| Microservices on Kubernetes, Java 25 / Spring Boot 4                    | 21.1, 21.2             |
| APISIX, Keycloak, token with MFI ID and role                            | 13.1; 18.1             |
| Three tenancy levels, RLS, tenant directory                             | 5.2; FR-PLT-010 to 015 |
| Temporal workflows (maker-checker, payout, period close, onboarding)    | 13.2                   |
| Outbox + Debezium, no Kafka                                             | 21.3; 18.3             |
| Two Tanzanian data centres, read replica                                | 22.2; 17.3             |
| Compliance mapping (Cloud 7(a), 9(e)(i); GN 679 regs 35(2), 45, 50, 54) | 22.3; 4.2; 12          |

### 26.4 Sources

All sources are the files in the SMSS project folder: SMSS WP2 Business
Architecture v1.0; SMSS Solution Architecture V2; Regulatory Reports
Needed, Tier 2; GN 679 (2019); FCP Amendment Regulations GN 298 (2025);
BoT CRB Regulations GN 416 (2012); BoT Cloud Computing Guidelines 2023;
National Microfinance Policy 2017; BoT Tier 2 register (14 August 2026).
Provider names in section 19 are expected counterparties and were not
verified against current licences.

