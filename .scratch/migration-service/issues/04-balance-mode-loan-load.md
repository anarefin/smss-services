# 04: Balance-mode loan load with loan-arithmetic and legacy flat-rate checks

**Requirements:** §23.2 Loan arithmetic, §23.2 Interest method

**What to build:** The operator loads active loans in balance mode (one of the two FR-MIG-002 modes): outstanding principal, interest due, fees due, arrears per instalment as at cutover, and the remaining schedule. Staging checks the arithmetic, rejects rows that do not add up, and flags legacy flat-rate loans to be kept on their contractual terms.

**Blocked by:** #03 Bilingual load templates and staging load with identity and count checks

**Status:** ready-for-agent

- [ ] Given a balance-mode loan where disbursed − principal paid ≠ principal outstanding, or the schedule does not sum to the contract, when validated, then the row is rejected with a stable code.
- [ ] Given a legacy flat-rate loan, when validated, then it is accepted, flagged legacy_flat, and kept on its contractual terms to maturity (BR-MEM-005; LC-03); no new flat loan can be created through migration.
- [ ] Amounts are exact decimals (NUMERIC(18,2)), never floating point; value dates and cutover date are kept separate.
- [ ] Staging tables for balance-mode loans have `mfi_id NOT NULL`, RLS and FORCE ROW LEVEL SECURITY, with RLS tests.
- [ ] ≥ 90 % line coverage on the service package.
