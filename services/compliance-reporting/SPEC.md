# compliance-reporting – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Regulatory profiles, return lifecycle, monthly CRB file and disputes, complaints, conduct monitoring, board/governance reporting, the CDC-fed reporting store and the report catalogue (XLSX/PDF/CSV rendering).

---

## 12. Compliance & Reporting

Compliance & Reporting produces every regulatory output under the MFI's
own licence, keeps the complaints register, monitors conduct and runs
AML case management. Financial returns come only from closed books;
credit, conduct and operational reports come from validated records
without waiting for the close. Every output keeps its cutoff, approval
evidence and submission history.

### 12.1 Regulatory profiles

- **FR-CMP-001** Each MFI is assigned a regulatory profile
  (jurisdiction + provider type + flags such as housing_lender,
  digital_lender, holds_cash_collateral). The profile decides which
  outputs the MFI must produce, their templates, calendar, approvers and
  submission channel (Regulatory Reports note §7).

- **FR-CMP-002** Reporting calendar per MFI generated from the profile:
  each obligation has period, due date rule (for example "monthly, by
  day N after period end"), preparer, approver, and reminders at T-5 and
  T-1 working days **\[Default\]**.

- **FR-CMP-003** Templates are data: each return template has version,
  effective dates, sheet and cell layout, line definitions as queries
  over the reporting store, and validation rules. Loading a new BoT
  template version needs no code release (OI-04).

### 12.2 Return lifecycle

- **FR-CMP-010** States: scheduled → generated → validated (or
  validation_failed) → reviewed → approved → submitted → acknowledged
  (or rejected) → superseded when corrected.

- **FR-CMP-011** Generation reads a snapshot at the reporting cutoff
  from the read replica. Financial lines require the period to be
  closed; the generator refuses otherwise.

- **FR-CMP-012** Validation runs template rules (totals, cross-sheet
  checks, tie-out to trial balance and to portfolio report) and lists
  failures with drill-down to source records.

- **FR-CMP-013** Approval by the MFI's designated officer with MFA. The
  approved pack is frozen (PDF + XLSX + source data extract + hash).

- **FR-CMP-014** Submission: by channel configured for the obligation:
  BoT portal upload (manual, with the officer uploading and recording
  the BoT acknowledgement reference), email with read receipt, or API
  where BoT provides one (OI-11). Every submission stores who, when,
  channel, file hash and acknowledgement. In this edition every channel
  is served by SIM-BOT, which returns an acknowledgement reference or a
  rejection; the submitted file is watermarked as simulated (INT-007).

- **FR-CMP-015** Corrections to a submitted return follow the MFI
  approval and BoT procedure; deletion of a submitted return requires
  the BoT prescribed form (FR-INS-013) and keeps the original as
  superseded.

### 12.3 Credit reference bureau file

- **FR-CMP-020** Monthly CRB file for every existing and new facility as
  at month-end (BR-CMP-001), per bureau the MFI contracts with, in the
  format the BoT/bureau specification prescribes (OI-12). Content:
  borrower identification (reg. 35(6) fields), facility details,
  balances, instalment amounts, arrears, DPD, classification, status
  changes (closed, written off), guarantors where required. Until the
  bureau specification arrives (OI-12) the file follows the SMSS interim
  bureau schema (SIM-011), validated by SIM-CRB-A and SIM-CRB-B.

- **FR-CMP-021** Pre-submission validation against the bureau schema;
  records failing identity checks are listed for correction, not
  silently dropped.

- **FR-CMP-022** Bureau rejection files are imported, matched to
  records, and opened as correction tasks; resubmission is tracked
  (FileRejected event). In this edition rejection files come from the
  bureau simulators.

- **FR-CMP-023** CRB disputes: a dispute received from a bureau or
  borrower opens a case with a 15-working-day clock (BR-CMP-002);
  outcome and corrected data are sent back and logged. In this edition
  bureau disputes are raised from the simulator console.

### 12.4 Complaints register

- **FR-CMP-030** Complaints captured from any channel (branch, DFA,
  phone, SMS keyword, email, letter, BoT referral). Fields: complainant,
  member link, loan link, channel, category (BoT complaint categories,
  OI-13), description, received date and time, acknowledgement sent,
  assigned officer, resolution, final decision letter, satisfied yes/no,
  escalated to BoT.

- **FR-CMP-031** SLA clocks per category from FCP Schedule 1 as amended:
  credit facilities 14 days; loan statement request 48 hours; mobile
  financial services 12 hours (BR-CMP-005). Breach alerts at 75% of the
  SLA.

- **FR-CMP-032** Final decision is always notified in writing (SMS +
  letter), stating the right to refer to BoT if not satisfied (FCP reg.
  48–49).

- **FR-CMP-033** BoT-referred complaints carry the 10-day response clock
  (BR-CMP-006).

- **FR-CMP-034** A complaint linked to a loan raises a flag on the loan
  visible in collections; recovery steps on a disputed amount pause
  until the complaint is resolved **\[Default\]**.

- **FR-CMP-035** Complaints reporting in the BoT format and frequency
  (reg. 54; 2025 complaints guidelines).

### 12.5 Conduct monitoring

- **FR-CMP-040** Dashboard and alerts for: refusal notices beyond 7
  days; collateral releases beyond 30 days; recovery started without
  notice (should be impossible; monitored as a control test); contacts
  outside permitted hours; complaints near SLA; statements not
  generated; fees charged not in agreement; loans with interest computed
  other than reducing balance (control test).

### 12.7 Management, governance and sector reporting (excluding FR-CMP-062, owned by sector-reports)


- **FR-CMP-060** Board pack generator: portfolio quality, PAR trends,
  provisioning, capital and liquidity, complaints, audit findings
  status, regulatory calendar status.

- **FR-CMP-061** Audit findings tracker: internal and external audit
  findings, management responses, owners, due dates, status (reg. 27(4),
  32(2)).

- **FR-CMP-063** Display obligations support: printable notices for
  audited statements display (reg. 26) and complaint channels in
  Kiswahili and English (reg. 54(2)–(3)).

### 16.5 Branch day, return, complaint (extract: rows for this package)

| Entity            | States in order                                                                                            | Key guards                                                                      |
|-------------------|------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------|
| Regulatory return | scheduled → generated → validated → reviewed → approved → submitted → acknowledged / rejected → superseded | Financial lines need closed period; approval MFA                                |
| Complaint         | received → acknowledged → under_investigation → resolved → closed / escalated_to_bot                       | SLA clock from received; written decision before resolved                       |

### 17.3 Reporting store (FR-SHR-110)

- **FR-SHR-110** A reporting schema on the read replica holds
  denormalised, MFI-partitioned views built from service schemas by
  CDC-fed projections: loan portfolio daily facts, month-end snapshots,
  GL balances by period, receipts, complaints. Reports and returns read
  only from here.

## 20. Report catalogue

Every report carries reporting period or as-of date, MFI identifier,
generation time, rule versions used, approval status (for regulatory
outputs) and version history. All are filterable by branch, region,
officer, product, and exportable to XLSX, CSV and PDF unless stated.
Regulatory outputs follow the BoT or bureau template once received
(OI-04, OI-12).

### 20.1 Regulatory and statutory

| ID      | Report                                                                                                                    | Recipient                            | Frequency                   | Source                                      |
|---------|---------------------------------------------------------------------------------------------------------------------------|--------------------------------------|-----------------------------|---------------------------------------------|
| RPT-R01 | Periodic BoT returns (financial position, income, portfolio, classification and provisioning, other prescribed schedules) | BoT                                  | As prescribed (reg. 50)     | Closed books + loan snapshot at same cutoff |
| RPT-R02 | CRB data file                                                                                                             | Each contracted bureau               | Monthly                     | Member and loan records                     |
| RPT-R03 | Loan classification and provisioning schedule                                                                             | BoT, auditors, board                 | Monthly                     | Month-end snapshot                          |
| RPT-R04 | Annual financial statements pack (4 statements + notes data)                                                              | BoT via auditor, display at branches | Annual; due within 4 months | Closed year                                 |
| RPT-R05 | Capital and liquidity position                                                                                            | BoT as required; board               | Monthly, plus on breach     | Closed books                                |
| RPT-R06 | Capital restoration plan                                                                                                  | BoT                                  | Within 30 days of shortfall | Template + finance data                     |
| RPT-R07 | Complaints report                                                                                                         | BoT                                  | As BoT requires             | Complaints register                         |
| RPT-R08 | STR and AML reports                                                                                                       | FIU                                  | Event-driven                | AML cases                                   |
| RPT-R09 | Governance and institutional change submissions                                                                           | BoT                                  | Event-driven                | Institution records                         |
| RPT-R10 | Quarterly published rates and fees                                                                                        | Newspapers, website                  | Quarterly                   | Product versions                            |

### 20.2 Credit portfolio

| ID      | Report                                                                                | Frequency                 |
|---------|---------------------------------------------------------------------------------------|---------------------------|
| RPT-P01 | Portfolio outstanding (by product, branch, officer, sector, gender, region)           | Daily                     |
| RPT-P02 | PAR 1 / 30 / 60 / 90 and trend                                                        | Daily, month-end official |
| RPT-P03 | Arrears ageing and due-vs-collected (repayment rate)                                  | Daily                     |
| RPT-P04 | Disbursements and repayments register                                                 | Daily                     |
| RPT-P05 | Restructured loans register                                                           | Monthly                   |
| RPT-P06 | Write-offs and recoveries                                                             | Monthly                   |
| RPT-P07 | Sectoral and geographical lending analysis                                            | Monthly                   |
| RPT-P08 | Loan-size distribution                                                                | Monthly                   |
| RPT-P09 | Collateral register and disposals                                                     | On demand                 |
| RPT-P10 | Pipeline: applications by stage, processing time vs policy target, refusals by reason | Daily                     |

### 20.3 Finance and liquidity

| ID      | Report                                                                          | Frequency |
|---------|---------------------------------------------------------------------------------|-----------|
| RPT-F01 | Trial balance, GL detail, journal listing                                       | On demand |
| RPT-F02 | Statement of financial position, income statement, cash flow, changes in equity | Monthly   |
| RPT-F03 | Budget vs actual (budget uploaded by MFI)                                       | Monthly   |
| RPT-F04 | Cash, bank and wallet balances and reconciliation status                        | Daily     |
| RPT-F05 | Customer liabilities vs segregated account                                      | Daily     |
| RPT-F06 | Suspense and reconciliation items ageing                                        | Daily     |
| RPT-F07 | Borrowings and funding maturity profile                                         | Monthly   |
| RPT-F08 | Branch day status and exceptions                                                | Daily     |

### 20.4 Customer, conduct and compliance

| ID      | Report                                            | Frequency |
|---------|---------------------------------------------------|-----------|
| RPT-C01 | CRB submission summary and rejection report       | Monthly   |
| RPT-C02 | Complaints by category, SLA performance, outcomes | Monthly   |
| RPT-C03 | Conduct controls dashboard (section 12.5)         | Daily     |
| RPT-C04 | AML alerts and cases summary (MLRO only)          | Monthly   |
| RPT-C05 | Regulatory calendar status                        | Daily     |
| RPT-C06 | Audit findings tracker                            | Monthly   |
| RPT-C07 | User access review                                | Quarterly |

### 20.5 Operational

| ID      | Report                                                               | Frequency |
|---------|----------------------------------------------------------------------|-----------|
| RPT-O01 | Officer productivity: clients, loans, collections, meetings attended | Daily     |
| RPT-O02 | DFA device sync status and unsynced items                            | Real time |
| RPT-O03 | Officer custody balances and differences                             | Daily     |
| RPT-O04 | Centre meeting attendance and financial education delivered          | Monthly   |

### 17.2 Entities by schema (extract: rows for this package)

| Schema (service) | Entity                                                                | Key columns                                                                                                                                       |
|------------------|-----------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------|
| compliance       | reg_profile, obligation, return_template, return_instance, submission | template version, cutoff, status, file hash, ack_ref                                                                                              |
| compliance       | crb_file, crb_record_error, crb_dispute                               | bureau, month, counts, status                                                                                                                     |
| compliance       | complaint, complaint_event                                            | category, sla_due_at, status, decision_doc_id                                                                                                     |
| compliance       | aml_alert, aml_case, str                                              | rule, score, mlro_id, decision, fiu_ref                                                                                                           |
