# 13: Guarantors, draft collateral and application documents

**Requirements:** FR-ORG-005, FR-ORG-006

**What to build:** On an application, staff link member guarantors or capture non-member guarantors, record collateral offered as draft collateral items, and attach supporting documents (business photos, income evidence, collateral documents, ID copies) held in the documents service with type, hash and capture metadata.

**Blocked by:** #12 Loan application capture, submit and withdraw; documents#01 Publish the documents contract

**Status:** ready-for-agent

- [ ] Guarantor is either an existing member reference or a non-member with name, NIDA, phone, address, relationship and income (NIDA and phone encrypted)
- [ ] Guarantor count checked against the product version's collateral requirements at recommend time
- [ ] Collateral offered captured as draft collateral items (§9.8) with type allowed by the product
- [ ] Documents stored via the documents service; application keeps type, document reference, SHA-256 hash and capture metadata (user, time, device/GPS where given)
- [ ] Idempotency-Key on every add; RLS test for guarantor and document_set tables; tests named after FR-ORG-005, FR-ORG-006
