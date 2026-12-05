# 14: Collateral register and collateral state machine

**Requirements:** FR-LSV-070

**What to build:** Staff record collateral against a loan with its full reg. 41(2) particulars and valuation, and move it through offered → pledged → released (release itself happens at settlement, #18; disposal path in #15). The register is readable per loan and per member.

**Blocked by:** #03 Loan activation from payout, first schedule and loan view; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] FR-LSV-070: Collateral holds type (land title, motor vehicle, household goods, business equipment, livestock, salary assignment, guarantee, cash collateral), description, identifiers (title number, registration number, serial), owner, location, valuation (date, valuer, market value, forced sale value), insurance, documents held and where, status.
- [ ] FR-LSV-070: Status transitions follow §16.5 only (offered → pledged → released or under_disposal → disposed); an invalid transition returns problem+json with a stable code.
- [ ] Create collateral requires an Idempotency-Key; audit record written in the same transaction.
- [ ] RLS test for collateral and valuation tables; cross-MFI isolation test on the endpoints; tests named after requirement IDs; ≥90 % line coverage on service package.
