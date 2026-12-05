# 19: MFI suspension and BoT management take-over

**Requirements:** FR-PLT-030, FR-PLT-031

**What to build:** An SSE operator suspends an MFI on a BoT administrative measure, licence revocation (including reg. 60(1)(c) suspension of lending) or contract non-payment, with a logged reason. Suspension blocks new loans and payouts while collections, statements, complaints and reporting keep running. Under reg. 51 the SSE can, with documented authority, re-point MFI admin rights to a BoT-appointed manager.

**Blocked by:** #03 MFI register import, admission check and tenant directory; #05 Keycloak realm, MFI organisations, token claims and password policy; #12 Generic MakerChecker approval tasks with deterministic workflow IDs

**Status:** ready-for-agent

- [ ] FR-PLT-030: suspension sets tenant status suspended with reason (BoT measure, licence revocation, non-payment) and writes an audit record; lifting it is logged the same way
- [ ] FR-PLT-030: while suspended, new loans and payouts are blocked and collections, statements, complaints and reporting continue
- [ ] Suspend, lift and take-over each publish institution.MfiStatusChanged in the same transaction; enforcement is by the chassis MFI status guard (smss-chassis#17) (G3).
- [ ] FR-PLT-031: take-over requires an SSE workflow with documented authority (document reference) and maker-checker approval; MFI admin role is removed from existing admins and granted to the BoT-appointed manager in Keycloak
- [ ] Idempotency-Key on suspend, lift and take-over; tests named after FR-PLT-030 and FR-PLT-031
