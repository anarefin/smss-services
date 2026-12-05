# 06: Maker-checker member data changes and death recording

**Requirements:** FR-MEM-007 (+ D-10, D-12)

**What to build:** Staff change a member's phone, address or name; identity-field changes go through maker-checker and every change is logged with before and after values, and a self-reported phone change triggers re-verification. Staff record a member's death with a certificate under maker-checker, which moves the member to deceased and notifies loan-servicing, collections and notifications.

**Blocked by:** #05 NIDA e-KYC, AML screening and member readiness; documents#01 Publish the documents contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Identity-field changes (name, NIDA/alternative ID, date of birth, phone) create a pending change and an institution-iam approval task; applied only on institution.TaskDecided approve, with the guard re-checked (approver not maker)
- [ ] Non-identity changes (e.g. address) apply directly; every change audited with before/after values in the same transaction
- [ ] Self-reported phone change sets the phone unverified until re-verified by OTP or successful mobile money name lookup (AccountNameLookup via integration-hub, provider_mode = SIMULATED)
- [ ] customer.MemberUpdated emitted with changed non-sensitive fields and version, same transaction as the change
- [ ] Record death requires a certificate document reference and maker-checker; on approval member becomes deceased and customer.MemberDeceased (member, date of death, certificate ref) is emitted in the same transaction
- [ ] Idempotency-Key on change and record-death commands
- [ ] Open question: no contract exists for sending an OTP SMS for phone verification (FR-MEM-001/007); raise a change request to notifications/integration-hub or confirm name lookup is the only verification path
- [ ] Tests named after FR-MEM-007 and D-10
