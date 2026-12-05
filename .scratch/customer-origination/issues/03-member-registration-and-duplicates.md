# 03: Register individual and business members with duplicate detection

**Requirements:** FR-MEM-001, FR-MEM-002, FR-MEM-004

**What to build:** Branch staff or a field officer registers an individual member (or a micro/small business member) and gets a draft member with a member number. On capture the service checks for duplicates within the MFI; an exact NIDA/phone match or a fuzzy name+date-of-birth match holds the member for branch review, and no application can be started until the duplicate is resolved. Registration emits customer.MemberRegistered.

**Blocked by:** #02 Service skeleton on smss-chassis with tenancy, outbox and inbox baseline; rule-engine#01 Publish the rule-engine contract: evaluate, explain, rule administration API and rule.RuleVersionApproved

**Status:** ready-for-agent

- [ ] Individual member captures every FR-MEM-001 field (full name, sex, date of birth, 20-digit NIDA number, MSISDN, alternative ID with reason when NIDA unavailable, marital status, spouse, dependants, residence region/district/ward/street with optional GPS, occupation, ISIC sector, monthly income and expenses, language sw/en, photo, signature or thumbprint image as document references)
- [ ] NIDA number rejected unless exactly 20 digits; alternative ID (voter ID, driving licence, passport) accepted only with a reason
- [ ] Business member captures registered name, BRELA registration, TIN, directors, business address and sector (FR-MEM-002)
- [ ] NIDA number and phone stored encrypted; never appear in logs or events in clear
- [ ] Exact match on NIDA number or phone within the same MFI flags a suspected duplicate; fuzzy match on name plus date of birth uses Jaro-Winkler threshold from the rule engine ([Default] 0.92; rule key and version recorded on the duplicate decision)
- [ ] A suspected duplicate puts the member under_review for branch review (process A, E1); application creation for that member is refused with a stable problem code until resolved
- [ ] Duplicate resolution (confirm distinct / merge-reject) is maker-checker via an institution-iam task and audited
- [ ] No duplicate check across MFIs (an identical NIDA in another MFI is not flagged)
- [ ] Member row and customer.MemberRegistered outbox row (member, language, branch, officer) saved in one transaction; Idempotency-Key required on create
- [ ] RLS test for each new table; tests named after FR-MEM-001, FR-MEM-002, FR-MEM-004
