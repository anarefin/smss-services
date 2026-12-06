# 03: Append-only ingestion of audit records from every service

**Requirements:** FR-SHR-070

**What to build:** cdc-relay delivers each service's audit_outbox rows to POST /audit-records; audit appends each record once with actor, mfi_id, IP or device and before/after values. audit also records the catalogue events it consumes (customer.MemberReady, origination.LoanApproved, compliance.ReturnReady / ReturnSubmitted / FileRejected) and login and failed-login records from the Keycloak listener path.

**Blocked by:** #02 Audit skeleton: boots on smss-chassis with an append-only, day-partitioned log schema; cdc-relay#01 Publish the cdc-relay contract: event delivery to /events, subscription registry, audit-record delivery and reporting view; smss-chassis#09 Audit outbox writer (D-03)

**Status:** ready-for-agent

- [ ] Test FR-SHR-070: Given a service changes an entity, when the relay delivers its audit record, then the log holds one entry with actor, mfi_id, IP or device and before/after for changed fields.
- [ ] Redelivery of the same record is a no-op.
- [ ] Every action in the vocabulary (login, failed login, sensitive view, create, update, approval, rejection, export, configuration change, support access, DFA sync) is accepted and searchable.
- [ ] Consumed catalogue events are recorded through the inbox.
- [ ] Each record is stored under its own mfi_id; a platform-level record without an MFI is stored under the documented platform convention.
- [ ] Open question: the relay call carries a service token, not the tenant's; confirm that taking mfi_id from the audit record (validated against the envelope) is acceptable under "tenant from the token only".
