# customer-origination – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Member & Product (members, KYC, consents, groups, products, repeat eligibility) and Origination & Approval (application, appraisal, CRB enquiry, decision, approval matrix, KFS/agreement, payout release).

---

## 7. Member & Product

Member & Product owns members, groups, consents and product versions. It
runs inside the customer-origination service with its own schema. A
member becomes ready only when KYC, duplicate checks, AML screening and
consent are complete; only a ready member can apply for a loan.

### 7.1 Member onboarding and KYC

- **FR-MEM-001** Individual member record: full name, sex, date of
  birth, NIDA number (20 digits), phone (MSISDN, verified by OTP or by
  successful mobile money name lookup), alternative ID where NIDA is
  unavailable (voter ID, driving licence, passport, with reason),
  marital status, spouse name, dependants, residence (region, district,
  ward, street, GPS optional), occupation or business type, ISIC
  economic sector, monthly income and expenses, preferred language (sw
  or en), photo, signature or thumbprint image. These cover the reg.
  35(6) credit-information fields and the reg. 38(1) application fields
  that belong to the person.

- **FR-MEM-002** Business members (micro and small enterprises):
  registered name, BRELA registration, TIN, directors, business address,
  sector.

- **FR-MEM-003** NIDA e-KYC: verify NIDA number and biometric or
  demographic match through the integration hub. Store the response
  reference, match score and timestamp, never the raw biometric. When
  NIDA is unavailable, capture can continue as kyc_pending, but the
  member cannot reach ready. In this edition the IdentityVerification
  port is served by SIM-NIDA (19.3); its unavailable trigger (19.4)
  exercises the kyc_pending path.

- **FR-MEM-004** Duplicate detection within the MFI: exact match on NIDA
  number or phone; fuzzy match on name plus date of birth (Jaro-Winkler
  0.92 or higher **\[Default\]**). A suspected duplicate is held for
  branch review (process A, E1); no application until resolved.
  Duplicates across MFIs are never checked inside SMSS; that is the
  CRB's role.

- **FR-MEM-005** AML customer due diligence at onboarding: synchronous
  call to the AML service to screen against sanctions and PEP lists; a
  hit holds the member for the MLRO (section 12.6).

- **FR-MEM-006** Member statuses: draft, kyc_pending, under_review,
  ready, inactive, blacklisted (internal only, reason and approver
  required), deceased, exited. Emits MemberReady on reaching ready.

- **FR-MEM-007** Member data changes (phone, address, name) are
  maker-checker for identity fields and logged with before and after
  values. A self-reported change of phone triggers re-verification.

### 7.2 Consents

- **FR-MEM-010** Consent record types: credit_information (reg. 36; CRB
  reg. 24), data_processing (Personal Data Protection Act), marketing
  (FCP reg. 39(c)), group_guarantee. Each stores version of the consent
  text, language, capture channel, image of signed form or e-signature
  evidence, captured by, timestamp, and withdrawal if any.

- **FR-MEM-011** The physical signed consent location (branch file
  reference) shall be recorded so it can be produced to BoT or a CRB on
  request (CRB reg. 24(3)).

### 7.3 Groups and centres

- **FR-MEM-020** A group has a name, centre, formation date, leader,
  secretary, treasurer, members (min and max configurable, default 5–30
  **\[Default\]**), meeting schedule, and a joint-liability flag.

- **FR-MEM-021** Group lifecycle: forming, training, recognised, active,
  suspended, dissolved. Recognition requires completion of the MFI's
  mandatory financial education sessions (reg. 57), recorded with date,
  topics and attendance.

- **FR-MEM-022** A member may belong to one group per centre at a time;
  moving groups keeps history.

- **FR-MEM-023** For joint-liability groups, the group's uncovered
  default puts every member loan past due (BR-LSV-004).

### 7.4 Loan products

A product is versioned. A loan is always tied to the product version in
force on its approval date.

| Attribute                        | Notes                                                                                                                           |
|----------------------------------|---------------------------------------------------------------------------------------------------------------------------------|
| Code, name (sw, en), description | Shown in key facts statement                                                                                                    |
| Lending model                    | Individual, group (joint liability), group (individual liability)                                                               |
| Purpose list, sectors allowed    | Picklists from platform reference                                                                                               |
| Housing flag                     | Applies housing classification (BR-LSV-008)                                                                                     |
| Amount min/max, tenor min/max    | Within lending-policy limits per product and per borrower (reg. 37(2)(d))                                                       |
| Repayment frequency              | Weekly, fortnightly, four-weekly, monthly, bullet, custom (irregular schedule entered at approval)                              |
| Interest rate                    | Nominal annual rate, min/max range; reducing balance only (BR-MEM-002)                                                          |
| Interest basis                   | Actual/365 **\[Default\]** or 30/360; per-period equal instalment (annuity) or equal principal                                  |
| Grace period                     | None, principal-only grace, or full grace with capitalisation off by default (reg. 37(2)(l))                                    |
| Fees                             | List of fee definitions (below)                                                                                                 |
| Late payment penalty             | Type (flat per missed instalment, or rate on overdue principal), cap, grace days; must appear in agreement (reg. 39(2)(h))      |
| Collateral requirements          | Types allowed, loan-to-value maximum (reg. 37(2)(g)), guarantor count, cash collateral % (blocked for individual money lenders) |
| Compulsory savings               | % of loan or fixed per instalment; blocked for individual money lenders                                                         |
| Insurance                        | Optional module: insurer, premium basis, mandatory or optional                                                                  |
| Eligibility rules                | Age range, membership age, attendance %, previous loan cycle, max concurrent loans, debt-service ratio limit                    |
| Repeat-loan ladder               | Maximum amount by cycle number and repayment performance                                                                        |
| Approval route                   | Reference to approval matrix (8.4)                                                                                              |
| Rounding                         | Instalment rounding to TZS 100 **\[Default\]**, difference in last instalment                                                   |

- **FR-MEM-030** Fee definitions: name, type (processing,
  insurance_premium, late_penalty, recovery_cost, statement_on_request,
  other), basis (flat, % of principal, % of overdue), timing (upfront
  deducted, upfront paid, financed, per instalment, on event), VAT
  treatment, GL account, BoT approval reference. A fee without a BoT
  approval reference cannot be added to a product that is new after the
  rule date, nor raised (BR-MEM-003).

- **FR-MEM-031** Product activation is maker-checker by two MFI admins
  and shows the effective annual rate (EAR) for a sample loan, computed
  per section 15.6.

- **FR-MEM-032** Changing a live product creates a new version. Existing
  loans keep their version (BR-MEM-005).

- **FR-MEM-033** Price publication: the system produces the quarterly
  rate and fee schedule per product in Kiswahili and English for
  newspaper and website publication, and records the publication date
  (BR-CMP-007).

### 7.5 Repeat-loan eligibility

- **FR-MEM-040** On LoanClosed with outcome settled, the service
  computes eligibility for the next cycle from: maximum days past due
  during the loan, count of late instalments, group standing,
  attendance, and any open complaint or AML case. The result is advisory
  to the appraiser and is stored with the rule version used.

- **FR-MEM-041** A member with a written-off loan is not automatically
  eligible; a new application requires an approver one level above
  normal.

## 8. Origination & Approval

Origination & Approval owns the application, appraisal, decision, signed
documents and the payout transaction. It ends when it emits
PayoutConfirmed; Loan Servicing then activates the loan. This is process
A of WP2.

### 8.1 Application capture

- **FR-ORG-001** An application can be started by a field officer (DFA)
  or branch staff (web) for a ready member. Channel is recorded (dfa,
  branch_web, api).

- **FR-ORG-002** The application shall capture every reg. 38(1) field
  (BR-ORG-002): those already on the member record are shown for
  confirmation, and loan purpose, sector, amount requested, collateral
  offered, other loans outstanding, current income and expenses are
  entered per application.

- **FR-ORG-003** The application form includes the credit-information
  consent declaration (reg. 38(2)). Without a valid credit_information
  consent the application cannot be submitted.

- **FR-ORG-004** Group loans: one group application with a child
  application per member; each member's amount within the product's
  ladder; group approval of each member's request recorded (meeting
  minute reference).

- **FR-ORG-005** Guarantors: link existing members or capture non-member
  guarantors (name, NIDA, phone, address, relationship, income).
  Collateral offered is captured as draft collateral items (section
  9.8).

- **FR-ORG-006** Documents: business photos, income evidence, collateral
  documents, ID copies. Stored in the document service with type, hash
  and capture metadata.

### 8.2 Appraisal

- **FR-ORG-010** Eligibility check (synchronous rule-engine call):
  product rules, member status, concurrent loan limit, repeat-loan
  ladder, staff-loan flag, AML status.

- **FR-ORG-011** Credit bureau enquiry through the integration hub only
  after consent is verified. The report (PDF and structured summary),
  bureau name, enquiry reference and cost are stored and linked. A
  bureau outage lets the application proceed only if the product allows
  crb_optional_on_outage and an approver records the override reason. In
  this edition the bureaux are SIM-CRB-A and SIM-CRB-B; the enquiry cost
  comes from the tariff table (INT-006).

- **FR-ORG-012** Repayment capacity: the system computes the proposed
  instalment, net monthly surplus (income minus expenses minus existing
  obligations from the CRB report and self-declared), and the
  debt-service ratio. A ratio above the product limit (default 50% of
  net income **\[Default\]**) is a hard stop unless overridden at the
  next approval level.

- **FR-ORG-013** Appraisal record: field visit date and GPS, business
  assessment notes, collateral valuation, recommended amount, tenor and
  rate within product range, appraiser, recommendation.

### 8.3 Decision

- **FR-ORG-020** Decisions: approved, approved_with_changes (amount,
  tenor, rate, conditions), refused, returned_for_information. Each
  decision records approver, level, timestamp, reason code and comment.

- **FR-ORG-021** Refusal reasons are coded (for example CAPACITY,
  CRB_ADVERSE, KYC_FAIL, POLICY_LIMIT, COLLATERAL_INSUFFICIENT, OTHER).
  A refusal starts a 7-day clock (BR-ORG-006). The system sends the
  refusal notice by SMS in the member's language and produces a
  printable letter; the clock stops when the notice is delivered or the
  letter is marked handed over. Tasks breaching day 5 escalate to the
  branch manager.

- **FR-ORG-022** Approval validity: an approval expires if the agreement
  is not signed within 30 days **\[Default\]**. Expiry or any change of
  terms forces re-appraisal and new KFS and disclosure (process A, E3).

- **FR-ORG-023** Processing time from complete application to decision
  is measured against the lending-policy target (reg. 37(2)(o)) and
  reported.

### 8.4 Approval matrix

- **FR-ORG-030** The MFI configures approval levels per product as
  amount bands and cumulative exposure bands, each naming a role and
  number of approvers (1 or 2). Example default: up to TZS 1,000,000
  branch manager; up to 5,000,000 regional manager; above that, credit
  committee of two **\[Default\]**.

- **FR-ORG-031** Approvals run as a Temporal MakerChecker workflow with
  SLA timers and escalation. Approvers must sign in with MFA. Approval
  from the DFA is not allowed above the branch-manager level.

### 8.5 Disclosure and agreement

- **FR-ORG-040** Key facts statement (KFS) generated from approved
  terms: loan amount, nominal rate, every fee, EAR including all fees,
  schedule with principal, interest and fees per instalment, total
  repayable, computation method, late penalty, recovery charges,
  collateral and security notice, complaint channels and BoT escalation,
  early repayment right. In the borrower's chosen language (BR-ORG-005).

- **FR-ORG-041** Order is enforced: KFS signed, then agreement signed.
  The agreement cannot be generated as ready_to_sign until the signed
  KFS is uploaded or e-signed. Signed KFS is attached to the agreement
  record (BR-ORG-004).

- **FR-ORG-042** Loan agreement contains every reg. 39(2) element; the
  generator validates completeness and refuses to render with a missing
  element (BR-ORG-003). Plain-language wording; technical terms carry an
  explanation (FCP reg. 15).

- **FR-ORG-043** Guarantor disclosure per guarantor with the reg. 55
  fields; signed copy stored before payout.

- **FR-ORG-044** Signature capture: wet signature with scanned upload,
  thumbprint image, or on-device signature in the DFA with GPS and
  timestamp. Each signed document stores a SHA-256 hash; any later
  change produces a new version, never an overwrite.

- **FR-ORG-045** Templates are versioned per MFI, approved by
  maker-checker, and tied to the lending policy version whose loan forms
  BoT approved (BR-INS-002).

### 8.6 Payout

Payout is a Temporal saga LoanPayout driven by the payment tracker
(section 13.3). It is the only path by which money leaves the MFI for a
loan.

- **FR-ORG-050** On final approval and signed documents, the origination
  service creates one payout transaction with an internal transaction ID
  (ptx_id, UUIDv7), amount (principal minus upfront deducted fees, per
  product), channel (mobile money, bank transfer, TIPS via bank, cash at
  branch), beneficiary account and name.

- **FR-ORG-051** Beneficiary check before sending: mobile money name
  lookup or bank account name check where the channel supports it. A
  name mismatch above the fuzzy threshold blocks the payout for
  verification (process A, E4). Served by SIM-MM name lookup or SIM-BANK
  account check; the name-mismatch trigger (19.4) exercises process A,
  E4.

- **FR-ORG-052** Payout release requires a second approver
  (maker-checker) unless the amount is below an MFI-configured
  auto-release limit (default zero **\[Default\]**).

- **FR-ORG-053** The integration hub sends the instruction with ptx_id
  and attempt number as the idempotency reference. States are tracked
  separately: instruction accepted, settled (authoritative evidence of
  credit to borrower), reconciled (matched to statement).

- **FR-ORG-054** An unknown outcome (timeout, no callback) is never
  resent. The saga queries attempt status with backoff (30 s, 2 min, 10
  min, then hourly for 24 h **\[Default\]**). Only a provider-confirmed
  failure allows a new attempt, linked to the same ptx_id.

- **FR-ORG-055** While unconfirmed, the loan is payout_pending: no
  schedule, no interest, not in portfolio reports as disbursed.
  Disagreements between provider evidence and internal records go to the
  finance lead's exception queue with the evidence attached.

- **FR-ORG-056** Cash payout at branch: the cashier records the payout
  against the teller drawer; the borrower signs a payout receipt;
  settlement evidence is the signed receipt plus the till movement.

- **FR-ORG-057** On settlement evidence, the service emits
  PayoutConfirmed with ptx_id, value date (date of credit to borrower
  per provider) and evidence reference.

- **FR-ORG-058** Cancellation: an approved loan never paid out, or a
  payout reversed with provider evidence under maker-checker, moves to
  cancelled; any collateral and cash collateral is released and
  returned.

Acceptance (FR-ORG-054): Given attempt 1 for ptx_id X times out, when
the operator presses retry, then no new instruction is sent; the system
shows "status query in progress"; and only after the provider returns
FAILED for attempt 1 is attempt 2 created with the same ptx_id.

### 16.1 Loan application (Origination)

| From                           | Command          | To                                                   | Guard                                                      |
|--------------------------------|------------------|------------------------------------------------------|------------------------------------------------------------|
| —                              | create           | draft                                                | Member ready                                               |
| draft                          | submit           | submitted                                            | Reg. 38 fields complete; credit consent valid              |
| submitted                      | start appraisal  | in_appraisal                                         | Eligibility passed                                         |
| in_appraisal                   | recommend        | pending_approval                                     | Appraisal record complete; CRB report attached or override |
| pending_approval               | approve          | approved                                             | Approver within limit; MFA; not maker                      |
| pending_approval               | refuse           | refused                                              | Reason code; starts 7-day notice clock                     |
| pending_approval, in_appraisal | return           | draft                                                | Comment required                                           |
| approved                       | sign KFS         | kfs_signed                                           | KFS generated from approved terms                          |
| kfs_signed                     | sign agreement   | contracted                                           | Agreement complete; guarantor disclosures signed           |
| approved, kfs_signed           | expire           | expired                                              | 30 days without contract **\[Default\]**                   |
| contracted                     | release payout   | payout_pending                                       | Payout approved; beneficiary verified                      |
| payout_pending                 | payout confirmed | disbursed (terminal; loan created in Loan Servicing) | Settlement evidence                                        |
| approved … payout_pending      | cancel           | cancelled                                            | Maker-checker; no settled payout                           |
| draft, submitted               | withdraw         | withdrawn                                            | Applicant request                                          |

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| customer         | member                                                                | member_no, type, names, sex, dob, nida_no (enc), phone (enc), language, sector, status, kyc_ref, risk_rating                                      |
| customer         | group, group_membership                                               | centre_id, joint_liability, status, role, from/to                                                                                                 |
| customer         | consent                                                               | member_id, type, text_version, channel, evidence_doc_id, given_at, withdrawn_at                                                                   |
| customer         | product, product_version, fee_definition                              | code, version, params jsonb (validated by JSON Schema), bot_fee_approval_ref                                                                      |
| origination      | application, application_member                                       | member_id or group_id, product_version_id, amount, tenor, purpose, sector, channel, status                                                        |
| origination      | appraisal, crb_enquiry, decision                                      | capacity figures, dsr, bureau, report_doc_id, approver_id, level, reason_code                                                                     |
| origination      | guarantor, document_set                                               | type, signed_doc_id, hash, signed_at, gps                                                                                                         |
| origination      | payout                                                                | ptx_id, application_id, amount, channel, beneficiary, status                                                                                      |
