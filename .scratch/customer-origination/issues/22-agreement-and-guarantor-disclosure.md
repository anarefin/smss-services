# 22: Loan agreement and guarantor disclosure

**Requirements:** FR-ORG-041, FR-ORG-042, FR-ORG-043, BR-ORG-003, BR-ORG-004

**What to build:** After the KFS is signed, the system generates the loan agreement only when it contains every reg. 39(2) element, with the signed KFS attached; each guarantor receives a reg. 55 disclosure. When the agreement and all guarantor disclosures are signed the application becomes contracted.

**Blocked by:** #13 Guarantors, draft collateral and application documents; #21 Key facts statement generation and signature capture

**Status:** ready-for-agent

- [ ] Agreement cannot be generated as ready_to_sign until the signed KFS is uploaded or e-signed; signed KFS attached to the agreement record (BR-ORG-004)
- [ ] Generator validates all 12 reg. 39(2)(a)–(l) elements (including late penalty per reg. 39(2)(h)) and refuses to render with a stable problem code naming the missing element (BR-ORG-003)
- [ ] Plain-language wording; technical terms carry an explanation (FCP reg. 15)
- [ ] Guarantor disclosure per guarantor with MFI name and address, loan number, borrower, amount, grant date and guarantor signature; signed copy stored
- [ ] sign agreement (kfs_signed → contracted) only when the agreement is complete and every guarantor disclosure is signed
- [ ] Signed documents hashed (SHA-256), versioned never overwritten; Idempotency-Key on generate and sign
- [ ] Tests named after FR-ORG-041, FR-ORG-042, FR-ORG-043
