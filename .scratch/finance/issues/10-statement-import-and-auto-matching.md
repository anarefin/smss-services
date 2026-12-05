# 10: Statement import and auto-matching

**Requirements:** FR-FIN-020, FR-FIN-021

**What to build:** Every day by the configured time (default 10:00 EAT for the previous day), finance fetches wallet statements through the integration-hub StatementFetch port. Users can also upload bank statements as MT940, CSV or XLSX with a per-bank mapping. All statements come from SIM-MM / SIM-BANK. Lines match automatically: first exactly on provider transaction ID, then on amount plus value date ±1 day plus a fuzzy reference. Matched pairs are locked, and unmatched lines become reconciliation items with an owner and ageing.

**Blocked by:** #08 Posting rules for collections and payment events; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Flyway creates bank account, statement line, recon match and recon item tables; each `mfi_id NOT NULL`, RLS with FORCE ROW LEVEL SECURITY and an RLS test
- [ ] FR-FIN-020: The daily fetch time comes from the rule engine ([Default] 10:00 EAT, previous day; rule key and version recorded), not hard-coded
- [ ] FR-FIN-020: Given SIM-BANK MT940 and CSV files and an XLSX file, when uploaded via POST /statements:import (Idempotency-Key) with the bank's mapping, then lines are stored once; re-import of the same file creates no duplicates
- [ ] FR-FIN-020: Given a wallet account, when the scheduler runs, then the statement is fetched only via integration-hub (no direct provider call) and stored lines carry `provider_mode = SIMULATED`
- [ ] FR-FIN-021: Given a statement line and a book entry with the same provider transaction ID, when matched, then they are paired and locked
- [ ] FR-FIN-021: Given no ID match, when amount equals and value date is within ±1 day and reference fuzzy-matches, then they are paired and locked; otherwise the line becomes a recon item with owner and ageing
- [ ] Locked matches cannot be changed except by reversal under maker-checker
- [ ] Tests named after FR-FIN-020 and FR-FIN-021; ≥90 % line coverage on the service package
- [ ] Open question: fuzzy reference match threshold is not specified; make it a rule-engine parameter
