# 08: SIM-NIDA identity verification

**Requirements:** SIM-NIDA

**What to build:** The NIDA simulator answers the hub's IdentityVerification calls with demographic and biometric-match verification against the synthetic population registry, returning match score, name, date of birth, a placeholder photo and a provider reference. The §19.4 NIDA triggers let testers reach every exception route of member registration without configuring anything.

**Blocked by:** #06 Outcome palette, signed callback delivery to the hub and outage windows

**Status:** ready-for-agent

- [ ] Any registry NIDA number not matching another trigger → match with score 0.95 or higher, name, date of birth, placeholder photo and reference
- [ ] NIDA number ending 9001 → no record found
- [ ] Ending 9002 → demographic mismatch, match score 0.40
- [ ] Ending 9003 → timeout; ending 9004 → service unavailable
- [ ] Provider references are deterministic for the same seed and input (SIM-005)
- [ ] Every enquiry is recorded in the simulator's own per-MFI request log (RLS + RLS test) and visible in the console state view
- [ ] Tests named after SIM-NIDA trigger rows
