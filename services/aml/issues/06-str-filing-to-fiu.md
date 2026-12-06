# 06: STR filing to the FIU through the hub with submission evidence

**Requirements:** FR-CMP-053, SIM-011 (ref: interim goAML-style schema served by provider-sim)

**What to build:** When the MLRO decides str_filed, aml builds the STR in the SMSS interim goAML-style schema, submits it through the integration-hub FiuSubmission port to SIM-FIU, and stores the submission evidence; hub.SubmissionAcknowledged or hub.SubmissionRejected update the filing. STR records are kept per the AML retention class.

**Blocked by:** #04 MLRO cases from alerts and screening reviews with tipping-off controls; documents#01 Publish the documents contract; integration-hub#01 Publish the integration-hub contract (13 ports, callback intake, hub events)

**Status:** ready-for-agent

- [ ] Test FR-CMP-053: Given a case decided str_filed, when filed, then an STR in the interim schema reaches SIM-FIU and the filing records correlation ID and submission evidence.
- [ ] hub.SubmissionAcknowledged marks the STR acknowledged with the ack reference; hub.SubmissionRejected marks it rejected with reason and keeps it correctable and re-submittable.
- [ ] Filing records carry provider_mode = SIMULATED.
- [ ] Filing is idempotent; the same STR is never submitted twice for one decision.
- [ ] STR files are stored through documents; retention class is AML with a configurable period (OI-06).
- [ ] Only the MLRO and deputies can see that an STR exists.
- [ ] Open question: final FIU format and channel (OI-14).
