# sector-reports – specification

Source: SMSS SRS v1.0-mock (Simulated Integrations Edition). Verbatim extract of the sections this package owns (original numbering kept). Binding context for all packages is in `../../SHARED-CORE.md`.

**Scope:** Anonymised cross-MFI sector dataset (salted hashes, small-cell suppression, opt-in per indicator set) and the RPT-S01–S10 indicators for SSE/TAMFI/TAMIU/FSDT.

---

### 12.7 Management, governance and sector reporting (FR-CMP-062 only)

- **FR-CMP-062** Sector reporting for the SSE, TAMFI, TAMIU and FSDT:
  aggregated, anonymised indicators across MFIs (section 20.6). No
  borrower-level or MFI-identifying data leaves an MFI without that
  MFI's written opt-in per indicator set; MFI-level figures are shown
  only for groups of at least 5 MFIs **\[Default\]**.

### 17.3 Reporting store (FR-SHR-111)

- **FR-SHR-111** The sector dataset is a separate anonymised schema: no
  names, phone or NIDA; member keys replaced by per-MFI salted hashes;
  small cells (fewer than 5 records) suppressed.

### 20.6 Sector and impact indicators (SSE, TAMFI, TAMIU, FSDT)

Anonymised and aggregated per FR-CMP-062 and FR-SHR-111. Reported
monthly.

| ID      | Indicator                                 | Definition                                                                 |
|---------|-------------------------------------------|----------------------------------------------------------------------------|
| RPT-S01 | Active borrowers                          | Members with at least one open loan at period end                          |
| RPT-S02 | Female and youth borrowers                | Share of active borrowers female; aged 18–35 **\[Default\]**               |
| RPT-S03 | Rural and urban outreach                  | By ward classification from platform reference (OI-19)                     |
| RPT-S04 | MSME financing                            | Loans to business members or enterprise purposes, count and value          |
| RPT-S05 | Gross loan portfolio and PAR 30 by region | Sector totals                                                              |
| RPT-S06 | Average loan size and loan-size bands     | Sector totals                                                              |
| RPT-S07 | Digitisation                              | Share of receipts via mobile money and DFA vs branch cash; processing time |
| RPT-S08 | Platform adoption                         | MFIs live, branches, officers, devices                                     |
| RPT-S09 | Complaints rate                           | Complaints per 1,000 active borrowers                                      |
| RPT-S10 | Employment and enterprise outreach        | Self-reported jobs supported at application (optional field)               |
