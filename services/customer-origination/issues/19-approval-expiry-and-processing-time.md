# 19: Approval expiry and processing-time measurement

**Requirements:** FR-ORG-022, FR-ORG-023

**What to build:** An approval expires if the agreement is not signed within the validity period; expiry or any change of terms forces re-appraisal with new KFS and disclosure. The time from complete application to decision is measured against the lending-policy target and reported.

**Blocked by:** #17 Approval matrix and approval decisions; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Scheduler moves approved or kfs_signed applications to expired after the validity period ([Default] 30 days, from the rule engine with key and version) without contract
- [ ] Any change of approved terms invalidates generated KFS/agreement and returns the application to appraisal (process A, E3)
- [ ] Processing time (submitted → decision) stored per application and compared to the lending-policy target from institution-iam; exposed in the reporting view and an API
- [ ] Tests named after FR-ORG-022, FR-ORG-023
