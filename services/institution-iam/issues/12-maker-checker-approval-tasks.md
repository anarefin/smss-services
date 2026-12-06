# 12: Generic MakerChecker approval tasks with deterministic workflow IDs

**Requirements:** FR-SHR-030

**What to build:** Any business service raises an approval task (type, business key, amount, required permission, maker, SLA, deep link). A MakerChecker Temporal workflow, whose ID is deterministic from the business key, resolves eligible approvers from roles and approval limits, blocks the maker and any account linked to the same national ID, and on a decision emits institution.TaskDecided for the requesting service to execute (D-24). Starting the same task twice is a no-op.

**Blocked by:** #07 Staff records, Keycloak user link and bulk imports of branches, centres and staff; #10 Governance register with regulatory alerts and lending policy register; platform-compose#02 Compose infrastructure stack with health checks and per-service entry template; smss-chassis#16 Temporal worker and workflow conventions (tenant-aware workers, deterministic IDs, activity idempotency)

**Status:** ready-for-agent

- [ ] FR-SHR-030: the workflow ID is derived from the business key; creating a task twice with the same business key returns the existing task and starts no second workflow
- [ ] Eligible approvers are resolved from roles and approval-limit bands for the task amount (FR-SHR-002)
- [ ] The maker, and any account linked to the same NIDA number, cannot decide the task; attempts are refused with a stable problem+json code (FR-SHR-001)
- [ ] Deciding saves the decision and the institution.TaskDecided outbox row (task, business key, decision, approver, comment) in one transaction
- [ ] Deciding an already-decided task is refused; Idempotency-Key on create and decide
- [ ] Every decision writes an audit record; RLS test on task tables; tests named after FR-SHR-030
