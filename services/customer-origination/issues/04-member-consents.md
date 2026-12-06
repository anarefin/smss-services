# 04: Record and withdraw member consents

**Requirements:** FR-MEM-010, FR-MEM-011

**What to build:** Staff record a member's consents (credit_information, data_processing, marketing, group_guarantee) with the evidence and the physical file location, and can record a withdrawal. Other features (CRB enquiry, application submit, member readiness, marketing opt-in) can ask whether a valid consent of a given type exists.

**Blocked by:** #03 Register individual and business members with duplicate detection; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] Consent stores type, consent text version, language, capture channel, evidence document reference (signed form image or e-signature evidence held in the documents service), captured by, timestamp, and withdrawal timestamp if any
- [ ] Physical signed consent location (branch file reference) is recorded and retrievable for BoT/CRB production (CRB reg. 24(3))
- [ ] Withdrawal never deletes the record; a withdrawn consent is no longer valid from its withdrawal time
- [ ] Consent query answers "valid credit_information consent at time T" used by application submit and CRB enquiry
- [ ] Idempotency-Key on record and withdraw; audit record written in the same transaction
- [ ] RLS test for the consent table; tests named after FR-MEM-010, FR-MEM-011
