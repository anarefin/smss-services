# 14: Role-based masking of personal data in responses

**Requirements:** FR-SHR-091

**What to build:** A service annotates personal-data fields in responses with masking rules; the chassis masks them according to the caller's role and portfolio. Field officers see full phone numbers only for members in their own portfolio; sector analysts never see personal data.

**Blocked by:** #08 Service-to-service client-credentials JWT (outbound client and inbound verification); #13 Field-level encryption with keyed-hash search for NIDA number, phone and date of birth

**Status:** ready-for-agent

- [ ] Test FR-SHR-091: Given a field officer, when reading a member in their own portfolio, then the phone is shown in full; for a member outside it, then the phone is masked.
- [ ] Given a sector analyst, then no personal-data field is ever returned unmasked.
- [ ] Masking rules are configuration, not code changes per service.
- [ ] Audit records and logs apply the same masking.
