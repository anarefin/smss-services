# 25: Audit findings tracker

**Requirements:** FR-CMP-061, RPT-C06

**What to build:** Compliance records internal and external audit findings with management responses, owners, due dates and status (reg. 27(4), 32(2)), tracks them to closure and reports them monthly.

**Blocked by:** #02 Service skeleton on smss-chassis with tenant context, inbox/outbox and health in Compose

**Status:** ready-for-agent

- [ ] FR-CMP-061: create and update findings (source internal/external, finding, management response, owner, due date, status) with Idempotency-Key and audit records
- [ ] Findings past due raise exception.Raised to the owner role
- [ ] Findings table has `mfi_id`, RLS and RLS test; included in this package's reporting view
- [ ] RPT-C06: audit findings tracker, monthly, with the §20 header and export
- [ ] Tests named after FR-CMP-061, RPT-C06
