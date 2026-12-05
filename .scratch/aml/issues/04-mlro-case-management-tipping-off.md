# 04: MLRO cases from alerts and screening reviews with tipping-off controls

**Requirements:** FR-CMP-052

**What to build:** Every screening review and monitoring alert becomes a case the MLRO works: investigation notes, documents stored through the documents service, and a decision of no_action, monitor or str_filed. Cases and STR existence are visible only to the MLRO and designated deputies; other staff are never told, and the repeat-loan eligibility flag exposes only the neutral refer_to_mlro code.

**Blocked by:** #03 CDD screening against simulated sanctions and PEP lists with risk rating; documents#01 Publish the documents contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Case states and decisions (no_action, monitor, str_filed) are enforced; invalid transitions return INVALID_TRANSITION.
- [ ] Notes and documents are attached; documents are stored through the documents service.
- [ ] Test FR-CMP-052 tipping-off: Given a branch manager or loan officer token, when they request a case, a case list or a member's AML detail, then the response is identical to a non-existent resource, both at API and RLS level.
- [ ] GET /aml/members/{id}/eligibility-flag returns only refer_to_mlro or none (D-21).
- [ ] Decisions that need a second approver go through institution-iam POST /tasks and execute on institution.TaskDecided (D-24).
- [ ] Every view and change is audited; audit search for non-MLRO auditors does not reveal case existence.
- [ ] Open question: whether internal auditors and BoT examiners may see AML audit entries, given the tipping-off rule.
