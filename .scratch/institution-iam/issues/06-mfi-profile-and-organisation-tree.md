# 06: MFI profile and organisation tree (regions, branches, centres)

**Requirements:** FR-INS-001, FR-INS-002, FR-INS-003

**What to build:** An MFI admin maintains the MFI profile and builds the hierarchy MFI → optional region → branch → centre. Opening, relocating or closing a branch requires a recorded BoT approval reference and an uploaded approval letter, and a branch with active loans cannot close. Centres carry a meeting place, schedule and assigned field officer, and every centre change emits institution.CentreChanged for collections and customer-origination.

**Blocked by:** #03 MFI register import, admission check and tenant directory; documents#01 Publish the documents contract; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] FR-INS-001: profile holds legal name, trading name, provider type, licence number and date, TIN, registered and postal addresses, contact, financial year fixed 1 Jan–31 Dec (BR-FIN-001), base currency TZS, jurisdiction and minimum capital
- [ ] FR-INS-001: trading name is checked against the reg. 5 naming words via the rule engine, recording rule key and version
- [ ] FR-INS-001: minimum capital defaults from BR-FIN-002 via the rule engine; an override is accepted only with a BoT letter reference
- [ ] FR-INS-002: regions are optional; a centre belongs to exactly one branch and holds GPS point, place description, meeting day and time, frequency and assigned field officer
- [ ] FR-INS-002: creating or changing a centre saves the centre and an institution.CentreChanged outbox row in one transaction
- [ ] FR-INS-003: open, relocate and close are refused with a stable problem+json code unless a BoT approval reference and an approval-letter document are recorded (BR-INS-001)
- [ ] FR-INS-003: closing a branch that still has active loans is refused until its portfolio is transferred
- [ ] Open question: institution-iam owns no loan data. Which contract tells it a branch still has active loans (loan-servicing API, or completion of a portfolio transfer covering every centre of the branch)?
- [ ] RLS test for region, branch and centre tables; Idempotency-Key on every POST/PATCH; tests named after FR-INS-001..003
