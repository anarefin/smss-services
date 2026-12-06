# 06: Future-dated rule visibility with countdown to effective date

**Requirements:** FR-SHR-014

**What to build:** Once a future-dated rule version is approved, MFIs can see it immediately through a read API that lists upcoming versions with their effective date and days remaining, which web-workspace shows as a countdown banner.

**Blocked by:** #05 Maker-checker activation of rule versions by two SSE compliance administrators, and MFI tightening

**Status:** ready-for-agent

- [ ] Test FR-SHR-014: Given a version approved today with effective_from in 20 days, when an MFI user lists upcoming rules, then it appears with days remaining 20 (on the chassis clock).
- [ ] Unapproved drafts are never listed to MFIs.
- [ ] The listing is filtered to the MFI's jurisdiction and provider type.
- [ ] Days remaining follow simulated time when enabled.
