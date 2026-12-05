# 17: Monthly CRB file generation and pre-submission validation

**Requirements:** FR-CMP-020, FR-CMP-021, BR-CMP-001, RPT-R02

**What to build:** At month-end the service builds one CRB data file per bureau the MFI contracts with, covering every existing and new facility as at month-end, in the SMSS interim bureau schema (SIM-011) until the official specification arrives. Before submission it validates every record against the bureau schema and lists records failing identity checks for correction instead of dropping them.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose; #03 Reporting store and CDC-fed reporting projector

**Status:** ready-for-agent

- [ ] FR-CMP-020 / BR-CMP-001: file includes all existing and new facilities as at month-end; content covers reg. 35(6) borrower identification, facility details, balances, instalment amounts, arrears, DPD, classification, status changes (closed, written off) and guarantors where required
- [ ] One file per contracted bureau (SIM-CRB-A and SIM-CRB-B in this edition)
- [ ] FR-CMP-021: records failing schema or identity checks are listed as record errors for correction; record counts in = records in file + records in error
- [ ] RPT-R02: CRB data file, monthly, with the §20 header
- [ ] crb_file and record-error tables have `mfi_id`, RLS and RLS tests
- [ ] Tests named after FR-CMP-020, FR-CMP-021, BR-CMP-001, RPT-R02
