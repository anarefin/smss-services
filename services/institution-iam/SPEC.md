# institution-iam – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** MFI register, tenant directory, onboarding/tenancy-move/suspension/exit workflows, platform metering, institution profile, org tree, staff, governance, calendar, branch day, Keycloak identity, approvals/task inbox.

---

## 5. Platform, tenancy and MFI onboarding

The platform admits an MFI, places it at a tenancy level, configures it,
migrates its data, certifies opening balances and only then lets it
transact. The SSE operates the platform but never sees or decides an
MFI's business without that MFI's approval.

### 5.1 MFI register and tenant directory

- **FR-PLT-001** The platform shall hold an MFI register seeded from the
  BoT Tier 2 register (name, licence number, region, district,
  addresses, phone, email, operating status). The import shall keep the
  BoT spelling and flag duplicate or malformed licence numbers (the 14
  Aug 2026 file mixes formats such as MSP2-0956 and MSP2 – F84),
  normalising to MSP2-\<code\> for matching.

- **FR-PLT-002** An MFI may be admitted only if its licence number
  matches an operating entry. Revoked, closed or upgraded entries block
  admission.

- **FR-PLT-003** The tenant directory maps mfi_id to tenancy level,
  database cluster, schema or database name, jurisdiction profile,
  provider type, status (admitted, configuring, migrating, certified,
  live, suspended, exiting, exited) and placement history.

- **FR-PLT-004** mfi_id is a UUIDv7 issued by the platform. It is never
  derived from user input and never shown as an editable field.

### 5.3 MFI onboarding workflow

Onboarding is a Temporal workflow MfiOnboarding with these stages. Each
stage has an owner, a checklist and a gate; the workflow cannot skip a
gate.

| Stage       | Owner                    | Gate to pass                                                                                                                                                                                                                                                                                                                                                |
|-------------|--------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 1 Admit     | SSE operator             | Licence verified against register; service agreement signed; provider type and jurisdiction set; tenancy level chosen                                                                                                                                                                                                                                       |
| 2 Configure | MFI admin with SSE       | Branches, centres, chart of accounts mapped, products (with BoT fee approvals), approval limits, roles, users, payment accounts and credentials, segregated collateral bank account, SMS sender ID. In this edition simulator wallets, paybill, bank accounts (including the segregated account), credentials and SMS sender ID are generated automatically |
| 3 Migrate   | SSE migration team       | Members, groups, active loans with schedules, collateral, liabilities, GL balances loaded into staging; validation report clean or every exception dispositioned (section 23)                                                                                                                                                                               |
| 4 Certify   | MFI finance lead         | Customer count, every loan balance and GL reconcile to source; segregated liability balance independently evidenced; opening-balance certificate signed (MFA)                                                                                                                                                                                               |
| 5 Go live   | SSE operator + MFI admin | Dress rehearsal passed; users trained; DFA devices enrolled; first branch day opened                                                                                                                                                                                                                                                                        |

- **FR-PLT-020** A shortfall between customer liabilities for cash
  collateral, guarantees or compulsory savings and the segregated bank
  balance shall block stage 4. The block can be lifted only by recording
  a counsel-confirmed remediation reference and any regulatory
  authorisation (WP2 §8). The shortfall is never written off
  automatically.

- **FR-PLT-021** The opening-balance certificate shall be a PDF
  generated from the reconciliation results, listing every adjustment
  with its evidence, signed electronically by the finance lead, and
  stored immutably.

- **FR-PLT-022** No financial transaction can be posted for an MFI
  before its certificate exists.

### 5.4 MFI suspension and exit

- **FR-PLT-030** Suspension (on BoT administrative measure, licence
  revocation or non-payment per contract) blocks new loans and payouts,
  keeps collections, statements, complaints and reporting running, and
  is logged with its reason. Reg. 60(1)(c) suspension of lending maps to
  this state.

- **FR-PLT-031** BoT management take-over (reg. 51) shall be supported
  by re-pointing MFI admin rights to a BoT-appointed manager on SSE
  workflow with documented authority.

- **FR-PLT-032** Exit: the MFI receives a complete export within 10
  working days **\[Default\]**: every table as CSV (UTF-8) with a JSON
  schema and data dictionary, documents in original format, GL in a
  standard trial-balance and journal layout, and SHA-256 checksums.
  After the MFI confirms receipt, data is retained read-only for the
  legal retention period (OI-06) and then destroyed with a certificate.

### 5.5 Platform charging

- **FR-PLT-040** The platform shall meter per MFI: active loans,
  members, users, DFA devices, SMS sent, provider calls (NIDA, CRB and
  the rest; simulated in this edition and priced from the tariff table
  in INT-006) and storage. A monthly usage statement per MFI shall
  support the SSE's cost-allocation method, which each MFI must show in
  its BoT cloud application (Cloud para. 9(c)). Pricing itself is
  configured by the SSE.

## 6. Institution & Branch

Institution & Branch owns the MFI's licence profile, its organisation
tree, staff, governance records and the branch day. In the solution it
runs inside the platform institution-iam service (Solution Architecture
slide 7).

### 6.1 Organisation structure

- **FR-INS-001** The MFI profile shall hold legal name, trading name
  (reg. 5 naming words checked), provider type, licence number and date,
  TIN, registered and postal addresses, contact, financial year (fixed 1
  Jan–31 Dec per BR-FIN-001), base currency TZS, jurisdiction, minimum
  capital applicable (default from BR-FIN-002, overridable only with a
  BoT letter reference).

- **FR-INS-002** The hierarchy is MFI → region → branch → centre.
  Regions are optional for small MFIs. A centre belongs to one branch
  and has a meeting place (GPS point and description), meeting day and
  time, frequency, and an assigned field officer.

- **FR-INS-003** A branch can be opened, relocated or closed only after
  a BoT approval reference and approval-letter upload are recorded
  (BR-INS-001). A branch with active loans cannot close until its
  portfolio is transferred.

- **FR-INS-004** Portfolio transfer moves centres, members and loans
  between officers or branches with full history and a dated transfer
  record; open receipts on the old officer's device sync first, or the
  device-loss procedure applies (14.8).

### 6.2 Staff and governance records

- **FR-INS-010** Staff records hold name, NIDA number, nationality,
  role, branch, start and end date. Adding a non-Tanzanian requires a
  BoT approval reference; the system blocks a sixth active non-Tanzanian
  without an additional authorisation reference (BR-INS-003).

- **FR-INS-011** Governance register: board members (at least two
  Tanzanians, reg. 18; board not required for individual money lenders),
  CEO, significant shareholders (5% or more), internal auditor
  (qualification and appointment date, reg. 27(2)), external auditor
  (engagement years, BR-INS-005). The system raises alerts for: board
  with fewer than two Tanzanians, external auditor in a fourth
  consecutive year, auditor vacancy at 60 and 90 days.

- **FR-INS-012** Lending policy register: version, board approval date,
  BoT approval reference, effective date, next review due (3 years,
  BR-INS-002), and the policy parameters SMSS uses (approval limits,
  follow-up procedures, restructuring criteria, write-off levels,
  staff-loan terms, processing-time target). Products and workflows
  reference the policy version in force.

- **FR-INS-013** Regulatory change submissions (2026 Guidance Note): the
  system shall provide templates and a tracked workflow for CEO or board
  changes, branch opening, relocation or closure, ownership change,
  foreign borrowing, name change, non-Tanzanian employment, lending
  policy and loan form changes, digital platform closure and deletion of
  an incorrectly submitted return. Each submission records the signed
  letter, supporting documents, submission date, BoT reference and
  decision. Exact form layouts follow the BoT templates (OI-04).

### 6.3 Business calendar

- **FR-INS-020** Platform holiday calendar for Tanzania (gazetted public
  holidays, Mainland and Zanzibar), editable by SSE; each MFI can add
  branch-level closures.

- **FR-INS-021** Due dates that fall on a non-working day roll to the
  next working day by default (configurable per product: next, previous
  or none). Rolling never changes the contractual instalment amount.

### 6.4 Branch day

A branch day has four statuses: open, closed, provisionally_closed,
reopened. Transactions can only be captured in a branch whose day is
open; DFA receipts made offline keep their own value dates whatever the
branch status.

- **FR-INS-030** Opening a day records opening vault cash (counted, two
  signatures) and checks the previous day is closed or provisionally
  closed.

- **FR-INS-031** Close checks: every officer's cash hand-over recorded;
  vault count entered; teller and vault balances agree with system; bank
  deposits for the day recorded; no unapproved receipts; DFA devices
  with unsynced items listed.

- **FR-INS-032** Exceptions are classified. **Operational** (device not
  yet synced with no cash difference, a pending approval with no money
  effect) allow a normal close and are carried forward with an owner.
  **Financial** (cash difference, receipt without matching cash,
  unexplained transaction evidence) block a normal close.

- **FR-INS-033** Provisional close requires approval by a user
  independent of the branch (finance lead or regional manager) within
  the MFI's threshold, keeps the exception visible with a named owner
  and ageing, and blocks month-end close if marked critical (process C,
  E2).

- **FR-INS-034** Reopening a closed day requires finance-lead approval
  and a reason; every transaction posted while reopened is flagged in
  the audit trail.

- **FR-INS-035** Closing a day emits BranchDayClosed (or
  BranchDayProvisionallyClosed) with the list of carried exceptions.

Acceptance (FR-INS-032): Given officer O handed over TZS 40,000 against
TZS 50,000 of validated receipts, when the manager attempts a normal
close, then close is refused with FINANCIAL_EXCEPTION_OPEN, a
custody-difference exception of TZS 10,000 exists against O, and the
borrowers' receipts stand in full.

### 13.1 Identity and access (call)

- **FR-SHR-020** Keycloak realm per environment, one organisation
  (Keycloak Organizations feature) per MFI plus one for the SSE. Users
  authenticate with OIDC authorization code + PKCE (web) or device-bound
  flow (DFA).

- **FR-SHR-021** Access token claims: sub, mfi_id, roles, scope
  (portfolio IDs, branch IDs, region IDs or mfi), acr (MFA level),
  device_id for DFA. Token lifetime 5 minutes; refresh 30 minutes idle,
  10 hours absolute **\[Default\]**.

- **FR-SHR-022** Password policy: minimum 10 characters,
  breached-password check against a bundled offline list (no external
  lookup service), lockout after 5 failures for 15 minutes. MFA by TOTP
  app; SMS OTP only as fallback for field staff.

- **FR-SHR-023** Joiner-mover-leaver: deactivating a staff record
  disables the account and revokes sessions and DFA device binding
  within 1 minute.

- **FR-SHR-024** Quarterly access review report per MFI listing users,
  roles, last login and dormant accounts (no login for 60 days
  auto-disabled **\[Default\]**).

### 13.2 Workflow and approvals (workflow)

- **FR-SHR-030** Temporal hosts these workflows: MakerChecker (generic),
  LoanPayout, PeriodClose, MfiOnboarding, TenancyMove, ReturnSubmission,
  CollateralDisposal. Each workflow ID is deterministic from its
  business key (for example payout-\<ptx_id\>) so starting it twice is a
  no-op.

- **FR-SHR-031** Approval tasks appear in a single task inbox per user
  with SLA, priority and delegation (out-of-office delegate within the
  same or higher role).

- **FR-SHR-032** Compensation: a saga step that fails after earlier
  steps succeeded runs the defined compensations, or parks the workflow
  in the exception queue with full context when compensation is unsafe
  (money already moved).

### 16.5 Branch day, return, complaint (extract: rows for this package)

| Entity            | States in order                                                                                            | Key guards                                                                      |
|-------------------|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------|
| Branch day        | open → closed or provisionally_closed → reopened → closed                                                  | Financial exceptions block closed; provisional close needs independent approver |

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| platform         | mfi                                                                   | licence_no, legal_name, provider_type, jurisdiction, tenancy_level, status, bot_register_ref                                                      |
| platform         | tenant_directory                                                      | mfi_id, cluster, db_name, schema_suffix, level, effective_from                                                                                    |
| platform         | reference tables                                                      | region, district, ward, bank, mno, isic_sector, holiday                                                                                           |
| institution      | branch, centre, region_unit                                           | code, name, address, gps, status, bot_approval_ref, officer_id                                                                                    |
| institution      | staff, user_link                                                      | nida_no, nationality, role, branch_id, keycloak_user_id, bot_approval_ref                                                                         |
| institution      | governance_person, auditor_engagement, lending_policy, bot_submission | as in 6.2                                                                                                                                         |
| institution      | branch_day, branch_day_exception                                      | business_date, status, opened_by, closed_by, approver_id, vault_count                                                                             |
