# 12: Loan application capture, submit and withdraw

**Requirements:** FR-ORG-001, FR-ORG-002, FR-ORG-003, BR-ORG-002

**What to build:** A field officer (DFA) or branch staff (web, api) starts a loan application for a ready member against an active product version, confirms member fields, enters the per-application reg. 38(1) fields, and submits it once all fields are complete and a valid credit-information consent exists. The applicant can withdraw a draft or submitted application. Creation emits origination.ApplicationReceived.

**Blocked by:** #04 Record and withdraw member consents; #05 NIDA e-KYC, AML screening and member readiness; #09 Product version activation with EAR preview

**Status:** ready-for-agent

- [ ] create → draft only for a ready member (guard); channel recorded as dfa, branch_web or api
- [ ] Member-held reg. 38(1) fields shown for confirmation; loan purpose, sector, amount, collateral offered, other loans outstanding, current income and expenses entered per application; amount and tenor within the product version range
- [ ] submit (draft → submitted) refused with a stable problem code listing missing fields unless all reg. 38(1) fields are complete (BR-ORG-002) and a valid credit_information consent declaration exists (reg. 38(2))
- [ ] withdraw from draft or submitted → withdrawn on applicant request
- [ ] Application row and origination.ApplicationReceived outbox row (application, member, channel) saved in one transaction; Idempotency-Key on create, submit, withdraw
- [ ] RLS test for application and application_member; tests named after FR-ORG-001..003
