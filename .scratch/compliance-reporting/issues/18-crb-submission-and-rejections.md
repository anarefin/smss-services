# 18: CRB file submission, rejection import and resubmission

**Requirements:** FR-CMP-022, RPT-C01

**What to build:** A validated CRB file is sent through the integration-hub CreditBureauFile port to the bureau simulator. Rejection files returned by the bureau are imported, matched to records and opened as correction tasks; corrected records are resubmitted and tracked. A monthly CRB submission summary and rejection report shows the outcome per bureau.

**Blocked by:** #17 Monthly CRB file generation and pre-submission validation; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Submission records bureau, month, counts, file hash, correlation id and `provider_mode = SIMULATED`
- [ ] FR-CMP-022: hub.SubmissionRejected with a rejection file ref imports the file, matches each rejected row to its record and opens a correction task; unmatched rows raise exception.Raised
- [ ] FR-CMP-022: resubmission is tracked against the original file; FileRejected event published (if confirmed in #01) in the same transaction as the status change
- [ ] hub.SubmissionAcknowledged marks the file accepted
- [ ] RPT-C01: CRB submission summary and rejection report, monthly
- [ ] Tests named after FR-CMP-022, RPT-C01
