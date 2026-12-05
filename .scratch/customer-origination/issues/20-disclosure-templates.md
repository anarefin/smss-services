# 20: Versioned disclosure templates tied to lending policy

**Requirements:** FR-ORG-045, BR-INS-002

**What to build:** Origination uses only MFI templates (KFS, agreement, guarantor disclosure, refusal letter) that are versioned, approved by maker-checker and tied to the lending-policy version whose loan forms BoT approved. Generating a document with a template not linked to the current approved lending-policy version is refused.

**Blocked by:** #02 Service skeleton on smss-chassis with tenancy, outbox and inbox baseline; documents#01 Publish the documents contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] Template selection by MFI, document type, language and current lending-policy version; template version recorded on each generated document
- [ ] Template approval is maker-checker (institution-iam task); unapproved templates cannot be used
- [ ] A template tied to a lending-policy version without a BoT approval reference is refused (BR-INS-002)
- [ ] Open question: whether template storage and approval live in documents (documents.TemplatePublished) or here; confirm ownership before implementing the approval step
- [ ] Tests named after FR-ORG-045
