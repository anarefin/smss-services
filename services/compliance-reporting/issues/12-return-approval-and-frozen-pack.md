# 12: Return approval with MFA and frozen pack

**Requirements:** FR-CMP-013

**What to build:** A reviewed return is sent for approval as a maker-checker task to the MFI's designated officer; the approver decides with MFA. On approval the pack is frozen: PDF, XLSX, source data extract and hash are stored through the documents service and the return moves to `approved`.

**Blocked by:** #11 Return validation with drill-down and review; documents#01 Publish the documents contract; institution-iam#01 Publish the institution-iam contract (OpenAPI, event schemas, reporting view)

**Status:** ready-for-agent

- [ ] FR-CMP-013: requesting approval creates an institution-iam task (business key = return, required permission = designated approver); the preparer cannot approve their own return
- [ ] On institution.TaskDecided (approved, with MFA asserted) the service re-checks its own guard (return still `reviewed`, approver is the designated officer) before moving to `approved`; rejected decisions return it to `generated` for rework
- [ ] Approval without MFA is refused with a stable problem+json code
- [ ] Frozen pack stores PDF, XLSX, source data extract and hash; any later change to the content is impossible (attempts fail with a stable code)
- [ ] State change, audit record and outbox row in one transaction
- [ ] Tests named after FR-CMP-013
